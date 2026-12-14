package com.vettyou.resumes;

import java.util.List;
import java.util.UUID;

import com.vettyou.matching.LineBacking;

/**
 * Show Evidence for one saved version. {@code printed} are bullets on the PDF. {@code potential} are lines that match
 * the posting but are not confirmed, so they are not on the resume; they are a preview, never a claim.
 */
public record ResumeEvidence(UUID resumeId, int version, String origin, List<Bullet> printed, List<Bullet> potential,
		String note) {

	static final String NOTE = "Each bullet links to the saved line it came from. Confirmed lines can be printed. "
			+ "Unconfirmed lines stay off the resume until you confirm them. Rejected lines and theoretical knowledge "
			+ "are never printed.";

	/** One bullet as printed, under its section and entry, with every saved line behind it. */
	public record Bullet(String section, String entry, String text, List<Proof> sources) {
	}

	/**
	 * One saved line. {@code quote} is the line exactly as saved. {@code status} is {@code confirmed},
	 * {@code unconfirmed}, {@code rejected}, or {@code theoretical}. {@code backs} are the posting requirements it
	 * shows; {@code reason} says why it was chosen.
	 */
	public record Proof(String kind, UUID sourceId, String label, String quote, String sourceVersion, String status,
			String setting, List<LineBacking> backs, String reason) {
	}

}
