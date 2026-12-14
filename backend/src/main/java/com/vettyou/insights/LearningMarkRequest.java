package com.vettyou.insights;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LearningMarkRequest(
		@NotBlank @Size(max = 200) String skill,
		@NotBlank @Pattern(regexp = "required|preferred", message = "Use required or preferred") String importance,
		@NotBlank @Pattern(regexp = "interested|learning|practicing|completed", message = "Choose interested, learning, practicing, or completed") String status) {
}
