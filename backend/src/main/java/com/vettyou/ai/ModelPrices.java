package com.vettyou.ai;

/**
 * Standard published prices, US dollars per 1,000,000 tokens, stored as micros per 1,000,000 tokens.
 * Source: OpenAI pricing page read on 2026-12-14. Cached input is not separated. An unknown model has no price.
 */
public final class ModelPrices {

	public static final String VERSION = "openai-standard-2026-12-14";

	private ModelPrices() {
	}

	/** Whole micros. Null when this table has no row for the model or the token counts are missing. */
	public static Long estimateMicros(String model, String kind, Integer promptTokens, Integer completionTokens) {
		if (promptTokens == null) {
			return null;
		}
		if ("embedding".equals(kind)) {
			if ("text-embedding-3-small".equals(model)) {
				return (promptTokens * 20_000L) / 1_000_000L;
			}
			return null;
		}
		if (completionTokens == null) {
			return null;
		}
		if ("gpt-5-mini".equals(model)) {
			return (promptTokens * 250_000L) / 1_000_000L + (completionTokens * 2_000_000L) / 1_000_000L;
		}
		return null;
	}

}
