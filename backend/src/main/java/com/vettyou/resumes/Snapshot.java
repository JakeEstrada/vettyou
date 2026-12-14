package com.vettyou.resumes;

import java.util.List;

import com.vettyou.matching.MatchResult;
import com.vettyou.matching.ResumeSkill;
import com.vettyou.templates.ResumeDocument;

/**
 * Everything a version showed when it was built, stored as JSON so it reads the same later. {@code drafted} is set
 * only for a printed AI draft: each bullet with the saved lines it cites. Older snapshots read it as null.
 */
record Snapshot(
		int format,
		String postingTitle,
		String postingCompany,
		ResumeDocument document,
		MatchResult match,
		Integer evidenceTotal,
		Integer evidenceTotalIfConfirmed,
		double readability,
		List<ReadCheck> checks,
		List<ResumeLine> lines,
		List<ResumeLine> leftOff,
		List<ResumeLine> toConfirm,
		List<ResumeSkill> skills,
		List<ResumeSkill> skillsLeftOff,
		List<ResumeSuggestion> suggestions,
		List<WorkOnItem> workOn,
		int pages,
		List<DraftLine> drafted) {

	/** One printed AI bullet: where it sits and the saved lines it was checked against. */
	record DraftLine(String section, String entry, String text, List<ResumeLine> sources) {
	}

}
