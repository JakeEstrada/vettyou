package com.vettyou.tailor;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "tailor_drafts")
public class TailorDraft {

	@Id
	private UUID id;

	@Column(name = "run_id", nullable = false)
	private UUID runId;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(nullable = false)
	private int version;

	@Column(nullable = false)
	private String origin;

	@Column(nullable = false)
	private String bullets;

	@Column(nullable = false)
	private String findings;

	@Column(name = "record_score", nullable = false)
	private String recordScore;

	@Column(name = "draft_score", nullable = false)
	private String draftScore;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected TailorDraft() {
	}

	static TailorDraft create(UUID runId, UUID userId, int version, String origin, String bullets, String findings,
			String recordScore, String draftScore) {
		TailorDraft draft = new TailorDraft();
		draft.id = UUID.randomUUID();
		draft.runId = runId;
		draft.userId = userId;
		draft.version = version;
		draft.origin = origin;
		draft.bullets = bullets;
		draft.findings = findings;
		draft.recordScore = recordScore;
		draft.draftScore = draftScore;
		return draft;
	}

	public UUID getId() {
		return id;
	}

	public UUID getRunId() {
		return runId;
	}

	public int getVersion() {
		return version;
	}

	public String getOrigin() {
		return origin;
	}

	public String getBullets() {
		return bullets;
	}

	public String getFindings() {
		return findings;
	}

	public String getRecordScore() {
		return recordScore;
	}

	public String getDraftScore() {
		return draftScore;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	void reviewed(String findings, String recordScore, String draftScore) {
		this.findings = findings;
		this.recordScore = recordScore;
		this.draftScore = draftScore;
	}

	@PrePersist
	void onCreate() {
		createdAt = Instant.now();
	}

}
