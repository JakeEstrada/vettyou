package com.vettyou.tailor;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.vettyou.matching.SourceLine;

/**
 * The agent harness. It decides the order: read the posting, retrieve this user's lines, then match.
 * Retrieval is a hint. The matcher still receives every saved line.
 */
@Component
public class AgentHarness {

	private final JobParser parser;

	private final EvidenceRetriever retriever;

	private final ExperienceMatcher matcher;

	public AgentHarness(TailorAgents agents, HybridRetrieval retrieval) {
		this.parser = new JobParser(agents);
		this.retriever = new EvidenceRetriever(retrieval);
		this.matcher = new ExperienceMatcher(agents);
	}

	public TailorWorkflow.MatchStage match(UUID userId, String posting, List<SourceLine> lines) {
		return match(userId, posting, lines, List.of());
	}

	/** {@code read} is a posting analysis already checked against this posting; empty means read it now. */
	public TailorWorkflow.MatchStage match(UUID userId, String posting, List<SourceLine> lines,
			List<RequirementItem> read) {
		List<RequirementItem> requirements = read.isEmpty() ? parser.parse(posting) : read;
		List<VectorHit> nearest = retriever.retrieve(userId, requirements, lines);
		List<RequirementMatch> matches = matcher.match(posting, requirements, lines, nearest);
		return new TailorWorkflow.MatchStage(requirements, matches, nearest);
	}

}
