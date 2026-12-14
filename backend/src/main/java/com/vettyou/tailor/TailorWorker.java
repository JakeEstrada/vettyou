package com.vettyou.tailor;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.vettyou.worker.ProcessRole;
import com.vettyou.worker.WorkKinds;
import com.vettyou.worker.WorkQueue;
import com.vettyou.worker.WorkerLoop;

import jakarta.annotation.PreDestroy;

/** Runs the model calls off the request thread. */
@Component
public class TailorWorker {

	private static final Logger log = LoggerFactory.getLogger(TailorWorker.class);

	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

	private final TailorService tailoring;

	private final TailorRunRepository runs;

	private final TailorDraftRepository drafts;

	private final ProcessRole process;

	private final WorkQueue queue;

	private final WorkerLoop loop;

	public TailorWorker(TailorService tailoring, TailorRunRepository runs, TailorDraftRepository drafts,
			ProcessRole process, WorkQueue queue, WorkerLoop loop) {
		this.tailoring = tailoring;
		this.runs = runs;
		this.drafts = drafts;
		this.process = process;
		this.queue = queue;
		this.loop = loop;
	}

	public void match(UUID runId) {
		dispatch(WorkKinds.TAILOR_MATCH, runId.toString(), () -> tailoring.analyzeAndMatch(runId));
	}

	public void write(UUID runId) {
		dispatch(WorkKinds.TAILOR_WRITE, runId.toString(), () -> tailoring.writeAndRevise(runId));
	}

	public void review(UUID runId, int version) {
		dispatch(WorkKinds.TAILOR_REVIEW, runId + ":" + version, () -> tailoring.reviewVersion(runId, version));
	}

	public void execute(String kind, String payload) {
		switch (kind) {
			case WorkKinds.TAILOR_MATCH -> tailoring.analyzeAndMatch(UUID.fromString(payload));
			case WorkKinds.TAILOR_WRITE -> tailoring.writeAndRevise(UUID.fromString(payload));
			case WorkKinds.TAILOR_REVIEW -> {
				String[] parts = payload.split(":", 2);
				tailoring.reviewVersion(UUID.fromString(parts[0]), Integer.parseInt(parts[1]));
			}
			default -> throw new IllegalArgumentException("Unknown tailor work: " + kind);
		}
	}

	private void dispatch(String kind, String payload, Runnable inline) {
		if (process.enqueues()) {
			UUID runId = UUID.fromString(payload.split(":", 2)[0]);
			runs.findById(runId).ifPresent(run -> queue.enqueue(run.getUserId(), kind, payload, kind + ":" + payload, 3));
			return;
		}
		if (process.inline()) {
			loop.begin();
			executor.execute(() -> {
				try {
					inline.run();
				}
				finally {
					loop.end();
				}
			});
		}
	}

	@EventListener(ApplicationReadyEvent.class)
	void resumeUnfinished() {
		if (!process.inline() && !process.enqueues()) {
			return;
		}
		List<TailorRun> waiting = runs.findByStatusIn(List.of(TailorRun.ANALYZING, TailorRun.WRITING, TailorRun.REVIEWING));
		for (TailorRun run : waiting) {
			if (TailorRun.ANALYZING.equals(run.getStatus())) {
				match(run.getId());
			}
			else if (TailorRun.WRITING.equals(run.getStatus())) {
				write(run.getId());
			}
			else {
				int version = drafts.findByRunIdAndUserIdOrderByVersionAsc(run.getId(), run.getUserId()).stream()
					.mapToInt(TailorDraft::getVersion)
					.max()
					.orElse(0);
				if (version > 0) {
					review(run.getId(), version);
				}
			}
		}
		if (!waiting.isEmpty()) {
			log.info("Re-queued {} tailor runs", waiting.size());
		}
	}

	@PreDestroy
	void stop() {
		loop.close();
		executor.shutdown();
		try {
			if (!executor.awaitTermination(20, TimeUnit.SECONDS)) {
				executor.shutdownNow();
			}
		}
		catch (InterruptedException ex) {
			executor.shutdownNow();
			Thread.currentThread().interrupt();
		}
	}

}
