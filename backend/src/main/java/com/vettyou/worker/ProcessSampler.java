package com.vettyou.worker;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;

/** Writes one row of process measurements. The row has no account data. */
@Component
public class ProcessSampler {

	private final JdbcTemplate jdbc;

	private final DataSource dataSource;

	private final ProcessIdentity identity;

	private final WorkerLoop loop;

	private final boolean enabled;

	public ProcessSampler(JdbcTemplate jdbc, DataSource dataSource, ProcessIdentity identity, WorkerLoop loop,
			@Value("${vettyou.ops.sample:true}") boolean enabled) {
		this.jdbc = jdbc;
		this.dataSource = dataSource;
		this.identity = identity;
		this.loop = loop;
		this.enabled = enabled;
	}

	@Scheduled(fixedDelayString = "${vettyou.ops.sample-ms:30000}")
	public void scheduled() {
		if (enabled) {
			sample();
		}
	}

	public void sample() {
		MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
		Pool pool = pool();
		jdbc.update("""
				INSERT INTO process_samples (
				    id, instance_id, role, heap_used_bytes, heap_max_bytes, rss_bytes, cpu_load,
				    pool_active, pool_idle, pool_waiting, pool_max, in_flight)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				""", UUID.randomUUID(), identity.instanceId(), identity.role(), heap.getUsed(), heap.getMax(), rss(),
				cpu(), pool.active, pool.idle, pool.waiting, pool.max, loop.inFlight());
		jdbc.update("DELETE FROM process_samples WHERE sampled_at < now() - interval '2 days'");
	}

	private static Long rss() {
		try {
			for (String line : Files.readAllLines(Path.of("/proc/self/status"))) {
				if (line.startsWith("VmRSS:")) {
					String digits = line.replaceAll("[^0-9]", "");
					if (!digits.isEmpty()) {
						return Long.parseLong(digits) * 1024L;
					}
				}
			}
		}
		catch (Exception ignored) {
			return null;
		}
		return null;
	}

	private static Double cpu() {
		if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean bean) {
			double load = bean.getProcessCpuLoad();
			if (load >= 0) {
				return load;
			}
		}
		return null;
	}

	private Pool pool() {
		try {
			HikariDataSource hikari = dataSource.unwrap(HikariDataSource.class);
			HikariPoolMXBean mx = hikari.getHikariPoolMXBean();
			if (mx == null) {
				return new Pool(0, 0, 0, hikari.getMaximumPoolSize());
			}
			return new Pool(mx.getActiveConnections(), mx.getIdleConnections(), mx.getThreadsAwaitingConnection(),
					hikari.getMaximumPoolSize());
		}
		catch (Exception ex) {
			return Pool.EMPTY;
		}
	}

	private record Pool(int active, int idle, int waiting, int max) {
		private static final Pool EMPTY = new Pool(0, 0, 0, 0);
	}

}
