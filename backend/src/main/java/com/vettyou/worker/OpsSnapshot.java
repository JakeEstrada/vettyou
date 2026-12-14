package com.vettyou.worker;

import java.util.List;

/** Operator view of demand. Counts and timings only. No payloads, addresses, or message text. */
public record OpsSnapshot(QueueStats queue, List<KindDepth> kinds, List<ProcessView> processes, ProviderView provider,
		List<Guideline> guidelines) {

	public record QueueStats(int queued, int running, int dead, Long oldestQueuedSeconds, int doneLastHour, Long p50Ms,
			Long p95Ms) {
	}

	public record KindDepth(String kind, int queued, int running) {
	}

	public record ProcessView(String role, int heapUsedMb, int heapMaxMb, Integer rssMb, Double cpuLoad, int poolActive,
			int poolIdle, int poolWaiting, int poolMax, int inFlight) {
	}

	public record ProviderView(String name, int inUse, int maxInFlight) {
	}

	public record Guideline(String id, String status, String reading, String guideline) {
	}

}
