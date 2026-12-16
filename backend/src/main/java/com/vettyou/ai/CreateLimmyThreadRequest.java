package com.vettyou.ai;

import java.util.UUID;

import jakarta.validation.constraints.Size;

public record CreateLimmyThreadRequest(UUID projectId,
		@Size(max = 120, message = "Keep the title under 120 characters") String title) {
}
