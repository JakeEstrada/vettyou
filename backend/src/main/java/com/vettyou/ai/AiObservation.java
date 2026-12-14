package com.vettyou.ai;

/** Metadata from one provider call. The prompt and the answer are not included. */
public record AiObservation(String model, String promptVersion, String kind, String status, Integer promptTokens,
		Integer completionTokens, int durationMs, int retries, int validationFailures, String errorCode) {
}
