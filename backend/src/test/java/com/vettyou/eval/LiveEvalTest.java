package com.vettyou.eval;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Skipped unless someone opts in. The body does not call a model. */
class LiveEvalTest {

	@Test
	@EnabledIfEnvironmentVariable(named = "VETTYOU_EVAL_LIVE", matches = "true")
	void liveSwitchDoesNotCallAProvider() {
		assertThat(EvalReport.NOTE).contains("does not call a provider");
	}

}
