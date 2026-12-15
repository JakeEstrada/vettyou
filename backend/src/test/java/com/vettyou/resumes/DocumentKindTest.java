package com.vettyou.resumes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DocumentKindTest {

	@Test
	void aResumeHeadingWinsUnlessTheFileIsNamedAsAReadmeOrCoverLetter() {
		String resume = """
				Avery Chen
				EXPERIENCE
				Nurse
				City Hospital
				""";

		assertEquals(DocumentKind.RESUME, DocumentKind.of("styles.txt", resume));
		assertEquals(DocumentKind.RESUME, DocumentKind.of("coverage-report.txt", resume));
		assertEquals(DocumentKind.README, DocumentKind.of("README.md", resume));
		assertEquals(DocumentKind.COVER_LETTER, DocumentKind.of("Cover Letter.pdf", resume));
	}

	@Test
	void aLetterOrAMarkdownNoteIsNotReadAsAResume() {
		assertEquals(DocumentKind.COVER_LETTER, DocumentKind.of("note.txt", """
				Dear hiring team,
				I looked after patients on a med-surg floor.
				"""));
		assertEquals(DocumentKind.README, DocumentKind.of("ward-notes.md", """
				# Ward Notes
				A checklist the night shift uses.
				"""));
		assertEquals(DocumentKind.RESUME, DocumentKind.of("other.pdf", "Avery Chen\nPortland, OR\n"));
	}

}
