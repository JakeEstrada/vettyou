package com.vettyou.ai;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record LimmyThreadDetailResponse(UUID id, UUID projectId, String title, Instant createdAt, Instant updatedAt,
		List<LimmyMessageResponse> messages) {

	static LimmyThreadDetailResponse from(LimmyThread thread, List<LimmyMessage> messages) {
		return new LimmyThreadDetailResponse(thread.getId(), thread.getProjectId(), thread.getTitle(),
				thread.getCreatedAt(), thread.getUpdatedAt(),
				messages.stream().map(LimmyMessageResponse::from).toList());
	}

}
