package com.vettyou.tailor;

import java.util.List;

import com.vettyou.matching.SourceLine;

/** Writes a draft from the accepted lines. It does not receive gap findings as material to invent. */
public final class ResumeWriter {

	private final TailorAgents agents;

	public ResumeWriter(TailorAgents agents) {
		this.agents = agents;
	}

	public List<DraftBullet> write(List<RequirementItem> requirements, List<RequirementMatch> matches,
			List<SourceLine> lines, List<Finding> feedback) {
		return agents.write(requirements, matches, lines, feedback);
	}

}
