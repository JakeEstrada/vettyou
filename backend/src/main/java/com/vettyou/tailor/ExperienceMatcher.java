package com.vettyou.tailor;

import java.util.List;

import com.vettyou.matching.SourceLine;

/** Asks which saved lines support each requirement. The checker drops a citation that is not on the line. */
public final class ExperienceMatcher {

	private final TailorAgents agents;

	public ExperienceMatcher(TailorAgents agents) {
		this.agents = agents;
	}

	public List<RequirementMatch> match(String posting, List<RequirementItem> requirements, List<SourceLine> lines,
			List<VectorHit> nearest) {
		return agents.match(posting, requirements, lines, nearest);
	}

	public List<RequirementMatch> match(String posting, List<RequirementItem> requirements, List<SourceLine> lines) {
		return agents.match(posting, requirements, lines);
	}

}
