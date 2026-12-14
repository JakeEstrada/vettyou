package com.vettyou.worker;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.vettyou.ai.AiActor;
import com.vettyou.jobs.JobReadWorker;
import com.vettyou.tailor.TailorWorker;

import jakarta.annotation.PreDestroy;

/** Claims queued rows for this role. Shutdown stops new claims and waits for the ones already running. */
@Component
@Conditional(PollingRoleCondition.class)
public class WorkPoller {

	private static final Logger log = LoggerFactory.getLogger(WorkPoller.class);

	private final WorkQueue queue;

	private final JobReadWorker jobs;

	private final TailorWorker tailoring;

	private final WorkerLoop loop;

	private final Set<String> kinds;

	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

	private final AtomicBoolean stopped = new AtomicBoolean(false);

	private final String workerId = "worker-" + UUID.randomUUID();

	public WorkPoller(WorkQueue queue, JobReadWorker jobs, TailorWorker tailoring, WorkerLoop loop, ProcessRole process) {
		this.queue = queue;
		this.jobs = jobs;
		this.tailoring = tailoring;
		this.loop = loop;
		this.kinds = process.kinds();
	}

	@PreDestroy
	void stop() {
		stopped.set(true);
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

	@Scheduled(fixedDelayString = "${vettyou.process.poll-ms:2000}")
	public void poll() {
		while (!stopped.get() && loop.accepting()) {
			var claimed = queue.claim(workerId, kinds);
			if (claimed.isEmpty()) {
				return;
			}
			loop.begin();
			executor.execute(() -> {
				AiActor.set(claimed.get().userId());
				try {
					run(claimed.get());
				}
				finally {
					AiActor.clear();
					loop.end();
				}
			});
		}
	}

	private void run(WorkItem item) {
		try {
			switch (item.kind()) {
				case WorkKinds.JOB_READ -> jobs.execute(UUID.fromString(item.payload()));
				case WorkKinds.TAILOR_MATCH, WorkKinds.TAILOR_WRITE, WorkKinds.TAILOR_REVIEW ->
					tailoring.execute(item.kind(), item.payload());
				default -> throw new IllegalStateException("No handler for work kind " + item.kind());
			}
			queue.complete(item.id());
		}
		catch (RuntimeException ex) {
			log.warn("Work item {} failed: {}", item.id(), ex.getMessage());
			queue.fail(item.id(), ex.getMessage());
		}
	}

}
