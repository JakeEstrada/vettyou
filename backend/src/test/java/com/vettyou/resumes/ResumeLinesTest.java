package com.vettyou.resumes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ResumeLinesTest {

	@Test
	void keepsSentencesAndDropsHeadingsForAnyProfession() {
		String resume = """
				Avery Chen
				SUMMARY
				Cared for assigned patients on a medical unit and recorded each medication.
				EXPERIENCE
				Registered Nurse
				County Clinic
				- Checked each weld on the structural steel before the crew left the site.
				Skills
				""";

		assertEquals(2, ResumeLines.split(resume).size());
		assertTrue(ResumeLines.split(resume).get(0).contains("assigned patients"));
		assertTrue(ResumeLines.split(resume).get(1).contains("structural steel"));
	}

}
