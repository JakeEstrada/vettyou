package com.vettyou.ai;

import java.time.Instant;
import java.util.UUID;

public record LimmyProjectResponse(UUID id, String name, Instant createdAt, Instant updatedAt) {

	static LimmyProjectResponse from(LimmyProject project) {
		return new LimmyProjectResponse(project.getId(), project.getName(), project.getCreatedAt(),
				project.getUpdatedAt());
	}

}
