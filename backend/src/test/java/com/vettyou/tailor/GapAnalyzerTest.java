package com.vettyou.tailor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class GapAnalyzerTest {

	@Test
	void partialAndMissingStayGapsAndSupportedDoesNot() {
		List<Gap> gaps = GapAnalyzer.analyze(
				List.of(new RequirementItem("R1", "required", "Java", "Java"),
						new RequirementItem("R2", "required", "Flight nursing", "Flight nursing"),
						new RequirementItem("R3", "preferred", "Charge", "Charge")),
				List.of(new RequirementMatch("R1", "supported", "Shown.", List.of()),
						new RequirementMatch("R2", "missing", "Not in the record.", List.of()),
						new RequirementMatch("R3", "partial", "Related only.", List.of())));
		assertThat(gaps).containsExactly(new Gap("R2", "missing"), new Gap("R3", "partial"));
	}

}
