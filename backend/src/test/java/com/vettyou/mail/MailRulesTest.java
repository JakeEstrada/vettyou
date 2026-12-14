package com.vettyou.mail;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MailRulesTest {

	@Test
	void thanksForApplyingIsAppliedNotMovingForward() {
		MailRules.Label label = MailRules.label("Thank you for applying to Hoag",
				"We received your application for Registered Nurse.");
		assertThat(label.category()).isEqualTo("applied");
		assertThat(label.quote()).containsIgnoringCase("thank you for applying");
	}

	@Test
	void anotherCandidateIsRejectedEvenWhenTheyThankTheApplicant() {
		MailRules.Label label = MailRules.label("Your application",
				"Thank you for applying. Unfortunately we chose another candidate.");
		assertThat(label.category()).isEqualTo("rejected");
		assertThat(label.quote()).containsIgnoringCase("another candidate");
	}

	@Test
	void aNewsletterStaysUnknown() {
		MailRules.Label label = MailRules.label("Your weekly jobs digest", "Here are roles you might like.");
		assertThat(label.category()).isEqualTo("unknown");
		assertThat(label.confidence()).isEqualTo("none");
		assertThat(MailRules.statusOf(label.category())).isEmpty();
	}

	@Test
	void anAssessmentIsNotAnApplicationStatus() {
		MailRules.Label label = MailRules.label("Next step", "Please complete the assessment for the nurse role.");
		assertThat(label.category()).isEqualTo("assessment");
		assertThat(label.confidence()).isEqualTo("high");
		assertThat(MailRules.statusOf("assessment")).isEmpty();
	}

	@Test
	void choosingATimeIsSchedulingUnlessItNamesAnInterview() {
		assertThat(MailRules.label("Times", "Please select a time that works for you.").category()).isEqualTo("scheduling");
		assertThat(MailRules.label("Times", "Please select a time for your interview.").category()).isEqualTo("interview");
	}

}
