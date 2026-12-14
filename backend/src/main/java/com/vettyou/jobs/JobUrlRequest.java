package com.vettyou.jobs;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record JobUrlRequest(
		@NotBlank(message = "Enter the job posting URL.") @Size(max = 2000, message = "That URL is too long.") String url) {
}
