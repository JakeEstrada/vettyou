package com.vettyou.interview;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record InterviewAnswerRequest(
		@NotBlank @Pattern(regexp = "professional|academic|personal|theoretical", message = "Choose professional, academic, personal, or theoretical") String setting,
		@NotBlank(message = "Describe the related work") @Size(max = 4000) String originalText) {
}
