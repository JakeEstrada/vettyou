package com.vettyou.tailor;

import java.util.List;

/** Keeps the findings the writer is allowed to act on. Gaps stay visible and are not rewritten into experience. */
public final class FeedbackAnalyzer {

	private FeedbackAnalyzer() {
	}

	public static List<Finding> actionable(List<Finding> findings) {
		return TailorChecks.actionable(findings);
	}

}
