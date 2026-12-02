package com.vettyou.tailor;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

/** Runs the model calls off the request thread. */
@Component
class TailorWorker {

	private static final Logger log = LoggerFactory.getLogger(TailorWorker.class);

	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

	private final TailorService tailoring;

	private final TailorRunRepository runs;

	private final TailorDraftRepository drafts;

	TailorWorker(TailorService tailoring, TailorRunRepository runs, TailorDraftRepository drafts) {
		this.tailoring = tailoring;
		this.runs = runs;
		this.drafts = drafts;
	}

	void match(UUID runId) {
		executor.execute(() -> tailoring.analyzeAndMatch(runId));
	}

	void write(UUID runId) {
		executor.execute(() -> tailoring.writeAndRevise(runId));
	}

	void review(UUID runId, int version) {
		executor.execute(() -> tailoring.reviewVersion(runId, version));
	}

	@EventListener(ApplicationReadyEvent.class)
	void resumeUnfinished() {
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
		executor.shutdownNow();
	}

}
