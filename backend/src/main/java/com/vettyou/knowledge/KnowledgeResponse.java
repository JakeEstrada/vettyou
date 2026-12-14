package com.vettyou.knowledge;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record KnowledgeResponse(
		UUID id,
		String sourceType,
		String setting,
		String employer,
		String title,
		LocalDate startDate,
		LocalDate endDate,
		String originalText,
		String normalizedText,
		String technologies,
		String status,
		String contentHash,
		Instant createdAt,
		Instant updatedAt) {

	static KnowledgeResponse from(KnowledgeEntry entry) {
		return new KnowledgeResponse(entry.getId(), entry.getSourceType(), entry.getSetting(), entry.getEmployer(),
				entry.getTitle(),
				entry.getStartDate(), entry.getEndDate(), entry.getOriginalText(), entry.getNormalizedText(),
				entry.getTechnologies(), entry.getStatus(), entry.getContentHash(), entry.getCreatedAt(),
				entry.getUpdatedAt());
	}

	public String dates() {
		if (startDate == null && endDate == null) {
			return "";
		}
		if (startDate == null) {
			return endDate.toString();
		}
		if (endDate == null) {
			return startDate.toString();
		}
		return startDate + " to " + endDate;
	}

	public String label() {
		if (title != null && !title.isBlank()) {
			return title;
		}
		if (employer != null && !employer.isBlank()) {
			return employer;
		}
		return sourceType;
	}

}
