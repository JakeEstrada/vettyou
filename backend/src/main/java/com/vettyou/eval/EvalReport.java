package com.vettyou.eval;

/**
 * Counts from the checked-in fixtures. Precision and recall are the exact-token channel. Citation accuracy is the
 * share of kept citations whose excerpt is in the cited line. The unsupported-claim rate is the share of fixture
 * claims that had no real quote and were refused. None of these numbers is a live model score.
 */
public record EvalReport(int truePositives, int falsePositives, int falseNegatives, int citationsKept,
		int citationsValid, int unsupportedClaims, int unsupportedCaught, String note) {

	public static final String NOTE = "These rates are Java checks on fixed fixtures. They are not a live model score and not an employer ATS score. A live provider run stays off unless VETTYOU_EVAL_LIVE=true, and that switch does not call a provider in this build.";

	public double precision() {
		int seen = truePositives + falsePositives;
		return seen == 0 ? 1d : truePositives / (double) seen;
	}

	public double recall() {
		int relevant = truePositives + falseNegatives;
		return relevant == 0 ? 1d : truePositives / (double) relevant;
	}

	public double citationAccuracy() {
		return citationsKept == 0 ? 1d : citationsValid / (double) citationsKept;
	}

	public double unsupportedClaimRate() {
		return unsupportedClaims == 0 ? 0d : unsupportedCaught / (double) unsupportedClaims;
	}

}
