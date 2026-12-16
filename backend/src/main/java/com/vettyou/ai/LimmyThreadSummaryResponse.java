package com.vettyou.ai;

import java.time.Instant;
import java.util.UUID;

public record LimmyThreadSummaryResponse(UUID id, UUID projectId, String title, Instant createdAt, Instant updatedAt) {

	static LimmyThreadSummaryResponse from(LimmyThread thread) {
		return new LimmyThreadSummaryResponse(thread.getId(), thread.getProjectId(), thread.getTitle(),
				thread.getCreatedAt(), thread.getUpdatedAt());
	}

}
