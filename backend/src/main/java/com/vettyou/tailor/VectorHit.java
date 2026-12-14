package com.vettyou.tailor;

/**
 * One saved line retrieved for a requirement. Distance is cosine distance when it came from pgvector: 0 is identical.
 * A negative distance means an exact or word hit. {@code reason} says which channels agreed. Older saved JSON has no
 * reason; a missing value is empty, not a match.
 */
public record VectorHit(String requirementId, String sourceId, String text, double distance, String reason) {

	public VectorHit {
		if (reason == null) {
			reason = "";
		}
	}

	public VectorHit(String requirementId, String sourceId, String text, double distance) {
		this(requirementId, sourceId, text, distance, "");
	}

}
