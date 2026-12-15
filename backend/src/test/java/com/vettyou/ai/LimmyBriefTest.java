package com.vettyou.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.vettyou.evidence.ClaimView;
import com.vettyou.profile.ExperienceText;
import com.vettyou.profile.ProfileResponse;

class LimmyBriefTest {

	@Test
	void aRecordKeepsApprovedLinesAndDropsRejectedOnes() {
		UUID project = UUID.randomUUID();
		String welder = LimmyBrief.render(blank(),
				List.of(new ExperienceText(UUID.randomUUID(), "Harbor Metal", "Welder", "", null, null, true,
						"Welded stainless pipe.")),
				List.of(), List.of(),
				List.of(new ClaimView(UUID.randomUUID(), project, "skill", "TIG", "trade", "stainless pipe", false, "approved"),
						new ClaimView(UUID.randomUUID(), project, "skill", "Nights", "floor", "med-surg nights", false, "candidate"),
						new ClaimView(UUID.randomUUID(), project, "skill", "Secret", "trade", "orbital welding secret", false,
								"rejected")),
				List.of(), List.of(), List.of());
		String nurse = LimmyBrief.render(blank(),
				List.of(new ExperienceText(UUID.randomUUID(), "City Hospital", "Nurse", "", null, null, true,
						"Worked a med-surg floor.")),
				List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

		assertThat(welder).contains("Harbor Metal").contains("stainless pipe").contains("Waiting for approval")
			.contains("med-surg nights");
		assertThat(welder).doesNotContain("orbital welding secret").doesNotContain("City Hospital");
		assertThat(nurse).contains("City Hospital").doesNotContain("Harbor Metal").doesNotContain("stainless pipe");
	}

	@Test
	void anEmptyAccountSaysNothingIsSaved() {
		assertThat(LimmyBrief.render(blank(), List.of(), List.of(), List.of(), List.of(), List.of(),
				List.of(), List.of())).contains("Nothing is saved on this account yet.");
	}

	private static ProfileResponse blank() {
		return new ProfileResponse("", "", "", "", "", "");
	}

}
