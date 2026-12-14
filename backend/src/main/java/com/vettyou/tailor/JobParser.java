package com.vettyou.tailor;

import java.util.List;

/** Reads a posting into requirements. Quotes that are not in the posting are dropped by the check inside the agent. */
public final class JobParser {

	private final TailorAgents agents;

	public JobParser(TailorAgents agents) {
		this.agents = agents;
	}

	public List<RequirementItem> parse(String posting) {
		return agents.analyze(posting);
	}

}
