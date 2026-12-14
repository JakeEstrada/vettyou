package com.vettyou.tailor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class CompatibilityScoreTest {

	private static final Map<String, Integer> WEIGHTS = Map.of("required", 50, "preferred", 15, "responsibility", 15);

	@Test
	void renormalizesAndLeavesUnverifiedOut() {
		CompatibilityScore.Result result = CompatibilityScore.score(WEIGHTS, List.of(
				new CompatibilityScore.Credit("R1", "required", "direct"),
				new CompatibilityScore.Credit("R1", "required", "missing"),
				new CompatibilityScore.Credit("R2", "preferred", "missing"),
				new CompatibilityScore.Credit("R3", "responsibility", "unverified"),
				new CompatibilityScore.Credit("R4", "eligibility", "direct")));
		assertThat(result.version()).isEqualTo("compat-1");
		assertThat(result.coverage()).containsEntry("required", 1d).containsEntry("preferred", 0d);
		assertThat(result.coverage()).doesNotContainKey("responsibility");
		assertThat(result.score()).isEqualTo(50d / 65d);
		assertThat(result.excluded()).contains("R3", "R4");
		assertThat(result.toString()).doesNotContain("ATS");
	}

	@Test
	void academicIsPartialCredit() {
		CompatibilityScore.Result result = CompatibilityScore.score(Map.of("required", 50),
				List.of(new CompatibilityScore.Credit("R1", "required", "academic"),
						new CompatibilityScore.Credit("R2", "required", "supported")));
		assertThat(result.coverage()).containsEntry("required", 0.75d);
		assertThat(result.score()).isEqualTo(0.75d);
	}

}
