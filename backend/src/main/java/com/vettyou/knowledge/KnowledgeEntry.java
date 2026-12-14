package com.vettyou.knowledge;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "knowledge_entries")
public class KnowledgeEntry {

	public static final String CANDIDATE = "candidate";

	public static final String APPROVED = "approved";

	public static final String REJECTED = "rejected";

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(name = "source_type", nullable = false)
	private String sourceType;

	@Column
	private String setting;

	@Column(nullable = false)
	private String employer;

	@Column(nullable = false)
	private String title;

	@Column(name = "start_date")
	private LocalDate startDate;

	@Column(name = "end_date")
	private LocalDate endDate;

	@Column(name = "original_text", nullable = false)
	private String originalText;

	@Column(name = "normalized_text", nullable = false)
	private String normalizedText;

	@Column(nullable = false)
	private String technologies;

	@Column(nullable = false)
	private String status;

	@Column(name = "content_hash", nullable = false, length = 64)
	private String contentHash;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected KnowledgeEntry() {
	}

	public static KnowledgeEntry create(UUID userId, KnowledgeRequest request, String normalized, String technologies,
			String contentHash) {
		KnowledgeEntry entry = new KnowledgeEntry();
		entry.id = UUID.randomUUID();
		entry.userId = userId;
		entry.status = CANDIDATE;
		entry.apply(request, normalized, technologies, contentHash, CANDIDATE);
		return entry;
	}

	public void apply(KnowledgeRequest request, String normalized, String technologies, String contentHash, String status) {
		this.sourceType = request.sourceType();
		this.employer = blank(request.employer());
		this.title = blank(request.title());
		this.startDate = request.startDate();
		this.endDate = request.endDate();
		this.originalText = request.originalText().strip();
		this.normalizedText = normalized;
		this.technologies = technologies;
		this.contentHash = contentHash;
		this.status = status;
		if (request.setting() != null && !request.setting().isBlank()) {
			this.setting = request.setting();
		}
	}

	public void decide(String status) {
		this.status = status;
	}

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		if (id == null) {
			id = UUID.randomUUID();
		}
		createdAt = now;
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}

	private static String blank(String value) {
		return value == null ? "" : value.strip();
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public String getSourceType() {
		return sourceType;
	}

	public String getSetting() {
		return setting;
	}

	public String getEmployer() {
		return employer;
	}

	public String getTitle() {
		return title;
	}

	public LocalDate getStartDate() {
		return startDate;
	}

	public LocalDate getEndDate() {
		return endDate;
	}

	public String getOriginalText() {
		return originalText;
	}

	public String getNormalizedText() {
		return normalizedText;
	}

	public String getTechnologies() {
		return technologies;
	}

	public String getStatus() {
		return status;
	}

	public String getContentHash() {
		return contentHash;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

}
