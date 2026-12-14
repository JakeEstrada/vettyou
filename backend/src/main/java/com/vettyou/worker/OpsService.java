package com.vettyou.worker;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Reads queue, process, and provider measurements. It does not read job payloads. */
@Service
public class OpsService {

	static final int RENDER_STARTER_MIB = 512;

	/** Resident set above this is tight on a 512 MB instance. The tuned image peaked near 278 MB. */
	static final int RSS_HEADROOM_MIB = 400;

	static final int QUEUE_GUIDELINE = 10;

	static final int WAIT_GUIDELINE_SECONDS = 15 * 60;

	private final JdbcTemplate jdbc;

	private final ProviderPermit permits;

	public OpsService(JdbcTemplate jdbc, ProviderPermit permits) {
		this.jdbc = jdbc;
		this.permits = permits;
	}

	public OpsSnapshot snapshot() {
		OpsSnapshot.QueueStats queue = queue();
		List<OpsSnapshot.KindDepth> kinds = kinds();
		List<OpsSnapshot.ProcessView> processes = processes();
		OpsSnapshot.ProviderView provider = new OpsSnapshot.ProviderView("openai", permits.inUse("openai"),
				permits.maxInFlight());
		return new OpsSnapshot(queue, kinds, processes, provider, guidelines(queue, processes, provider));
	}

	private OpsSnapshot.QueueStats queue() {
		record Count(String status, int n) {
		}
		List<Count> counts = jdbc.query("SELECT status, count(*) FROM work_items GROUP BY status",
				(rs, row) -> new Count(rs.getString(1), rs.getInt(2)));
		int queued = 0;
		int running = 0;
		int dead = 0;
		for (Count count : counts) {
			switch (count.status()) {
				case "queued" -> queued = count.n();
				case "running" -> running = count.n();
				case "dead" -> dead = count.n();
				default -> {
				}
			}
		}
		Long oldest = jdbc.queryForObject("""
				SELECT CAST(floor(extract(epoch FROM (now() - min(created_at)))) AS bigint)
				FROM work_items WHERE status = 'queued'
				""", Long.class);
		Integer done = jdbc.queryForObject("""
				SELECT count(*) FROM work_items
				WHERE status = 'done' AND finished_at > now() - interval '1 hour'
				""", Integer.class);
		List<Long> samples = jdbc.query("""
				SELECT (extract(epoch FROM (finished_at - started_at)) * 1000)::bigint
				FROM work_items
				WHERE status = 'done' AND started_at IS NOT NULL AND finished_at > now() - interval '1 hour'
				ORDER BY finished_at DESC
				LIMIT 500
				""", (rs, row) -> rs.getLong(1));
		List<Long> sorted = samples.stream().sorted().toList();
		return new OpsSnapshot.QueueStats(queued, running, dead, oldest, done == null ? 0 : done, percentile(sorted, 0.50),
				percentile(sorted, 0.95));
	}

	private List<OpsSnapshot.KindDepth> kinds() {
		return jdbc.query("""
				SELECT kind,
				       count(*) FILTER (WHERE status = 'queued'),
				       count(*) FILTER (WHERE status = 'running')
				FROM work_items
				WHERE status IN ('queued', 'running')
				GROUP BY kind
				ORDER BY kind
				""", (rs, row) -> new OpsSnapshot.KindDepth(rs.getString(1), rs.getInt(2), rs.getInt(3)));
	}

	private List<OpsSnapshot.ProcessView> processes() {
		return jdbc.query("""
				SELECT DISTINCT ON (instance_id)
				       role, heap_used_bytes, heap_max_bytes, rss_bytes, cpu_load,
				       pool_active, pool_idle, pool_waiting, pool_max, in_flight
				FROM process_samples
				WHERE sampled_at > now() - interval '2 minutes'
				ORDER BY instance_id, sampled_at DESC
				""", (rs, row) -> new OpsSnapshot.ProcessView(rs.getString(1), mb(rs.getLong(2)), mb(rs.getLong(3)),
						rs.getObject(4) == null ? null : mb(rs.getLong(4)),
						rs.getObject(5) == null ? null : rs.getDouble(5), rs.getInt(6), rs.getInt(7), rs.getInt(8),
						rs.getInt(9), rs.getInt(10)));
	}

	private static List<OpsSnapshot.Guideline> guidelines(OpsSnapshot.QueueStats queue,
			List<OpsSnapshot.ProcessView> processes, OpsSnapshot.ProviderView provider) {
		List<OpsSnapshot.Guideline> notes = new ArrayList<>();
		boolean deep = queue.queued() >= QUEUE_GUIDELINE;
		boolean slow = queue.oldestQueuedSeconds() != null && queue.oldestQueuedSeconds() >= WAIT_GUIDELINE_SECONDS;
		String queueStatus = deep && slow ? "past" : deep || slow ? "watch" : "within";
		notes.add(new OpsSnapshot.Guideline("queue", queueStatus,
				queue.queued() + " queued, oldest wait " + (queue.oldestQueuedSeconds() == null ? "none"
						: queue.oldestQueuedSeconds() + " seconds") + ".",
				"A second worker is worth considering when queued work stays above 10 items for 15 minutes. That is a guideline, not a requirement to add a service."));
		Integer rss = processes.stream().map(OpsSnapshot.ProcessView::rssMb).filter(value -> value != null)
			.max(Comparator.naturalOrder()).orElse(null);
		String memoryStatus = rss == null ? "watch" : rss >= RSS_HEADROOM_MIB ? "past" : "within";
		String memoryReading = rss == null ? "Resident memory was not in this sample."
				: "Highest resident set is " + rss + " MB.";
		notes.add(new OpsSnapshot.Guideline("memory", memoryStatus, memoryReading,
				"The free Render plan has 512 MB. On 2026-12-14 the tuned image peaked at 278 MB during boot, registration, and one PDF. Resident set above 400 MB is tight on that cap."));
		String providerStatus = provider.inUse() >= provider.maxInFlight() ? "watch" : "within";
		notes.add(new OpsSnapshot.Guideline("provider", providerStatus,
				provider.inUse() + " of " + provider.maxInFlight() + " OpenAI permits are in use.",
				"Another replica waits when every permit is in use. Raise the cap only after a week without provider rate-limit responses."));
		boolean poolFull = processes.stream().anyMatch(process -> process.poolMax() > 0 && process.poolWaiting() > 0);
		notes.add(new OpsSnapshot.Guideline("pool", poolFull ? "watch" : "within",
				poolFull ? "A process is waiting for a database connection." : "No process is waiting for a connection.",
				"Each process opens a small pool. A 0.25 CU Neon compute leaves about 105 direct connections. Stay under 70 percent of that limit before adding replicas."));
		notes.add(new OpsSnapshot.Guideline("cluster", "within",
				"Production is still one Render process.",
				"A shared cluster is a later option to reconsider around $150 a month of always-on Render compute for two months. The figure is a guideline."));
		return notes;
	}

	static Long percentile(List<Long> sorted, double fraction) {
		if (sorted.isEmpty()) {
			return null;
		}
		int index = (int) Math.ceil(fraction * sorted.size()) - 1;
		if (index < 0) {
			index = 0;
		}
		if (index >= sorted.size()) {
			index = sorted.size() - 1;
		}
		return sorted.get(index);
	}

	private static int mb(long bytes) {
		if (bytes < 0) {
			return 0;
		}
		return (int) (bytes / (1024 * 1024));
	}

}
