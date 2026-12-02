package com.vettyou.tailor;

/** One saved line pgvector ranked near a requirement. Distance is cosine distance: 0 is identical. */
public record VectorHit(String requirementId, String sourceId, String text, double distance) {
}
