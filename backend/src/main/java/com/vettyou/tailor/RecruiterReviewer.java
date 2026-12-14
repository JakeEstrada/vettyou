package com.vettyou.tailor;

import java.util.List;

import com.vettyou.matching.SourceLine;

/** A fresh review of the draft against the posting and the original lines. */
public final class RecruiterReviewer {

	private final TailorAgents agents;

	public RecruiterReviewer(TailorAgents agents) {
		this.agents = agents;
	}

	public Review review(String posting, List<RequirementItem> requirements, List<RequirementMatch> matches,
			List<SourceLine> lines, List<DraftBullet> bullets) {
		return agents.review(posting, requirements, matches, lines, bullets);
	}

}
