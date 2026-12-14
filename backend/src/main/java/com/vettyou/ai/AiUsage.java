package com.vettyou.ai;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Process-wide counts for an operator. Rows do not include an account id, a prompt, or an answer. This is not an
 * invoice.
 */
public record AiUsage(String priceVersion, String note, long calls, long failed, long promptTokens, long completionTokens,
		Long estimatedCostMicros, long retries, long validationFailures, List<Step> steps, List<AiRunView> recent) {

	/** One prompt version. The version names the step. It is not the prompt. */
	public record Step(String promptVersion, long calls, long failed, long promptTokens, long completionTokens) {
	}

	static final String NOTE = "These counts are estimated from the published token price. They are not an invoice. No prompt or answer text is stored.";

	public record AiRunView(UUID id, String provider, String model, String promptVersion, String kind, String status,
			Integer promptTokens, Integer completionTokens, Long estimatedCostMicros, int durationMs, int retries,
			int validationFailures, String errorCode, Instant createdAt) {

		static AiRunView from(AiRun run) {
			return new AiRunView(run.getId(), run.getProvider(), run.getModel(), run.getPromptVersion(), run.getKind(),
					run.getStatus(), run.getPromptTokens(), run.getCompletionTokens(), run.getEstimatedCostMicros(),
					run.getDurationMs(), run.getRetries(), run.getValidationFailures(), run.getErrorCode(),
					run.getCreatedAt());
		}

	}

}
