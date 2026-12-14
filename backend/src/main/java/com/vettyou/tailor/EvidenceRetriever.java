package com.vettyou.tailor;

import java.util.List;
import java.util.UUID;

import com.vettyou.matching.SourceLine;

/** Hybrid retrieval for one account. A hit is a hint, not proof the person did the work. */
public final class EvidenceRetriever {

	private final HybridRetrieval retrieval;

	public EvidenceRetriever(HybridRetrieval retrieval) {
		this.retrieval = retrieval;
	}

	public List<VectorHit> retrieve(UUID userId, List<RequirementItem> requirements, List<SourceLine> lines) {
		return retrieval.search(userId, requirements, lines);
	}

}
