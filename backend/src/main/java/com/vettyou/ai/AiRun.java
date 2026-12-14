package com.vettyou.ai;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One provider call for one account. No prompt text, answer text, or secret. */
@Entity
@Table(name = "ai_runs")
public class AiRun {

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(nullable = false)
	private String provider;

	@Column(nullable = false)
	private String model;

	@Column(name = "prompt_version", nullable = false)
	private String promptVersion;

	@Column(nullable = false)
	private String kind;

	@Column(nullable = false)
	private String status;

	@Column(name = "prompt_tokens")
	private Integer promptTokens;

	@Column(name = "completion_tokens")
	private Integer completionTokens;

	@Column(name = "estimated_cost_micros")
	private Long estimatedCostMicros;

	@Column(name = "duration_ms", nullable = false)
	private int durationMs;

	@Column(nullable = false)
	private int retries;

	@Column(name = "validation_failures", nullable = false)
	private int validationFailures;

	@Column(name = "error_code", nullable = false)
	private String errorCode;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "posting_id")
	private UUID postingId;

	@Column(name = "tailor_run_id")
	private UUID tailorRunId;

	@Column(nullable = false)
	private String stage;

	protected AiRun() {
	}

	static AiRun record(UUID userId, AiObservation observation, UUID postingId, UUID tailorRunId, String stage) {
		AiRun run = new AiRun();
		run.id = UUID.randomUUID();
		run.userId = userId;
		run.postingId = postingId;
		run.tailorRunId = tailorRunId;
		run.stage = stage == null ? "" : stage;
		run.provider = "openai";
		run.model = observation.model() == null ? "" : observation.model();
		run.promptVersion = observation.promptVersion() == null ? "" : observation.promptVersion();
		run.kind = observation.kind();
		run.status = observation.status();
		run.promptTokens = observation.promptTokens();
		run.completionTokens = observation.completionTokens();
		run.estimatedCostMicros = ModelPrices.estimateMicros(run.model, run.kind, run.promptTokens, run.completionTokens);
		run.durationMs = observation.durationMs();
		run.retries = observation.retries();
		run.validationFailures = observation.validationFailures();
		run.errorCode = observation.errorCode() == null ? "" : observation.errorCode();
		run.createdAt = Instant.now();
		return run;
	}

	public UUID getId() {
		return id;
	}

	public String getProvider() {
		return provider;
	}

	public String getModel() {
		return model;
	}

	public String getPromptVersion() {
		return promptVersion;
	}

	public String getKind() {
		return kind;
	}

	public String getStatus() {
		return status;
	}

	public Integer getPromptTokens() {
		return promptTokens;
	}

	public Integer getCompletionTokens() {
		return completionTokens;
	}

	public Long getEstimatedCostMicros() {
		return estimatedCostMicros;
	}

	public int getDurationMs() {
		return durationMs;
	}

	public int getRetries() {
		return retries;
	}

	public int getValidationFailures() {
		return validationFailures;
	}

	public String getErrorCode() {
		return errorCode;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public UUID getPostingId() {
		return postingId;
	}

	public UUID getTailorRunId() {
		return tailorRunId;
	}

	public String getStage() {
		return stage;
	}

}
