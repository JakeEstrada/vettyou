package com.vettyou.knowledge;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record KnowledgeRequest(
		@NotBlank @Pattern(regexp = "certification|skill|resume|cover_letter|documentation|github_readme|accomplishment|interview|award|summary", message = "Choose a source type") String sourceType,
		@Size(max = 160) String employer,
		@Size(max = 160) String title,
		LocalDate startDate,
		LocalDate endDate,
		@NotBlank(message = "Text is required") @Size(max = 4000) String originalText,
		@Size(max = 500) String technologies,
		@Pattern(regexp = "professional|academic|personal|theoretical", message = "Choose professional, academic, personal, or theoretical") String setting) {
}
