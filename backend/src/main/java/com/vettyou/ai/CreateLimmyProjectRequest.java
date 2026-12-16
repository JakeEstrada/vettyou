package com.vettyou.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateLimmyProjectRequest(
		@NotBlank(message = "Name a project") @Size(max = 80, message = "Keep the project name under 80 characters") String name) {
}
