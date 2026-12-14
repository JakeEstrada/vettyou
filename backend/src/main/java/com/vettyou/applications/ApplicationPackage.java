package com.vettyou.applications;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.vettyou.ai.AiUsage;
import com.vettyou.jobs.JobService;
import com.vettyou.matching.MatchScore;
import com.vettyou.resumes.ReadCheck;
import com.vettyou.resumes.WorkOnItem;

/**
 * Everything generated for one posting, for the results page. The three measures are separate Vettyou estimates:
 * {@code qualification} is the posting against all confirmed evidence, {@code coverage} is what one resume version
 * prints, and {@code readability} is a check of that PDF file. None is an employer ATS score.
 */
public record ApplicationPackage(
		UUID postingId,
		String title,
		String company,
		String pay,
		String status,
		String error,
		String reader,
		String matcher,
		JobService.PostingSource source,
		Measure qualification,
		Measure coverage,
		Readability readability,
		List<Version> versions,
		UUID selectedResumeId,
		List<WorkOnItem> missing,
		int unconfirmedMatches,
		Interview interview,
		boolean evidenceChanged,
		List<String> staleReasons,
		boolean canRegenerate,
		boolean aiAvailable,
		AiRun aiRun,
		DraftApplication application,
		CoverLetter coverLetter,
		AiUsage.Generation aiUsage,
		List<Document> documents,
		String note) {

	static final String NOTE = "These are Vettyou estimates. None of them is an employer's ATS score or a hiring "
			+ "probability. They measure different things, so they are not before-and-after numbers.";

	/** One estimate with the formula that produced it and what it does and does not mean. */
	public record Measure(String name, Integer total, String explanation, MatchScore score, Integer version,
			String origin) {
	}

	/** A check of one PDF: the share of read-back checks it passed. Not on the 0 to 100 match scale. */
	public record Readability(int passed, int total, int pages, List<ReadCheck> checks, String explanation,
			Integer version) {
	}

	/** {@code origin} is {@code standard} or {@code ai}. {@code sent} marks the version frozen when applied. */
	public record Version(UUID id, int version, String origin, Instant createdAt, Integer coverage, boolean sent) {
	}

	/** Interview questions for this posting. {@code approved} answers are evidence; {@code waiting} need review. */
	public record Interview(int open, int answered, int dismissed, int waiting, int approved, int rejected) {
	}

	/** The newest AI tailor run. {@code printed} lists draft versions already printed as resume versions. */
	public record AiRun(UUID id, String status, String error, int drafts, Integer latestDraft, List<Integer> printed) {
	}

	/** The draft application opened for this posting. It is marked applied only by the person. */
	public record DraftApplication(UUID id, String status, Instant snappedAt, UUID sentResumeId,
			Integer sentResumeVersion, Integer sentScore) {
	}

	public record CoverLetter(UUID id, String title, String status) {
	}

	/** One downloadable file. {@code ready} is false with a {@code note} when it can't be made yet. */
	public record Document(String file, String url, boolean ready, String note) {
	}

}
