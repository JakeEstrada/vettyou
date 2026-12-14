package com.vettyou.resumes;

import java.time.Instant;
import java.util.UUID;

/** {@code origin} is {@code standard} or {@code ai}; an {@code ai} version names the run and draft it printed. */
public record TailoredResumeSummary(UUID id, int version, Instant createdAt, Integer total, String origin,
		UUID tailorRunId, Integer draftVersion) {
}
