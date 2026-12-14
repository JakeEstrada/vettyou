package com.vettyou.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ModelPricesTest {

	@Test
	void usesThePublishedStandardRates() {
		assertThat(ModelPrices.estimateMicros("gpt-5-mini", "chat", 1_000_000, 1_000_000)).isEqualTo(2_250_000L);
		assertThat(ModelPrices.estimateMicros("text-embedding-3-small", "embedding", 1_000_000, null)).isEqualTo(20_000L);
		assertThat(ModelPrices.estimateMicros("unknown-model", "chat", 10, 10)).isNull();
		assertThat(ModelPrices.estimateMicros("gpt-5-mini", "chat", null, 10)).isNull();
	}

}
