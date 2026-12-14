package com.vettyou.tailor;

import java.util.List;

/** The existing tailor coverage numbers. Java multiplies. This does not replace the direct/transferable match score. */
public final class ScoringEngine {

	private ScoringEngine() {
	}

	public static Scoreboard records(List<RequirementItem> requirements, List<RequirementMatch> matches) {
		return TailorScore.records(requirements, matches);
	}

	public static Scoreboard draft(List<RequirementItem> requirements, List<RequirementMatch> matches,
			List<DraftBullet> bullets, List<Finding> findings) {
		return TailorScore.draft(requirements, matches, bullets, findings);
	}

}
