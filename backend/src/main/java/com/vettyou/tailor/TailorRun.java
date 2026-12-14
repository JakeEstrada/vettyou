package com.vettyou.tailor;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "tailor_runs")
public class TailorRun {

	public static final String ANALYZING = "analyzing";

	public static final String MATCHED = "matched";

	public static final String WRITING = "writing";

	public static final String REVIEWING = "reviewing";

	public static final String READY = "ready";

	public static final String FAILED = "failed";

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(name = "posting_id", nullable = false)
	private UUID postingId;

	@Column(nullable = false)
	private String status;

	@Column(nullable = false)
	private String error;

	@Column(nullable = false)
	private String analysis;

	@Column(nullable = false)
	private String matches;

	@Column(nullable = false)
	private String nearest;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected TailorRun() {
	}

	static TailorRun start(UUID userId, UUID postingId) {
		TailorRun run = new TailorRun();
		run.id = UUID.randomUUID();
		run.userId = userId;
		run.postingId = postingId;
		run.status = ANALYZING;
		run.error = "";
		run.analysis = "";
		run.matches = "";
		run.nearest = "";
		return run;
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public UUID getPostingId() {
		return postingId;
	}

	public String getStatus() {
		return status;
	}

	public String getError() {
		return error;
	}

	public String getAnalysis() {
		return analysis;
	}

	public String getMatches() {
		return matches;
	}

	public String getNearest() {
		return nearest == null ? "" : nearest;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	void matched(String analysis, String matches, String nearest) {
		this.status = MATCHED;
		this.analysis = analysis;
		this.matches = matches;
		this.nearest = nearest == null ? "" : nearest;
		this.error = "";
	}

	void writing() {
		this.status = WRITING;
		this.error = "";
	}

	void reviewing() {
		this.status = REVIEWING;
		this.error = "";
	}

	void ready(String matches) {
		this.status = READY;
		this.matches = matches;
		this.error = "";
	}

	void fail(String message) {
		this.status = FAILED;
		this.error = message == null ? "" : message;
	}

	/** Keeps the saved analysis and evidence map so writing can start again without matching again. */
	void backToMatched() {
		this.status = MATCHED;
		this.error = "";
	}

	/** Nothing finished before the failure, so the match runs again. */
	void restart() {
		this.status = ANALYZING;
		this.error = "";
		this.analysis = "";
		this.matches = "";
		this.nearest = "";
	}

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		createdAt = now;
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}

}
