package com.vettyou.tailor;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.vettyou.matching.SourceLine;

/**
 * The agent harness. It decides the order: read the posting, retrieve nearest lines from pgvector, then match.
 * Retrieval is a hint. The matcher still receives every saved line.
 */
@Component
public class AgentHarness {

	private final TailorAgents agents;

	private final EvidenceVectorStore vectors;

	public AgentHarness(TailorAgents agents, EvidenceVectorStore vectors) {
		this.agents = agents;
		this.vectors = vectors;
	}

	public TailorWorkflow.MatchStage match(UUID userId, String posting, List<SourceLine> lines) {
		List<RequirementItem> requirements = agents.analyze(posting);
		List<VectorHit> nearest = vectors.nearest(userId, requirements, lines);
		return new TailorWorkflow.MatchStage(requirements, agents.match(posting, requirements, lines, nearest), nearest);
	}

}
