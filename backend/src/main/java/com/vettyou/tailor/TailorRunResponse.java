package com.vettyou.tailor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * {@code records} is the Vettyou estimate from the match alone (saved lines vs requirements). It is set as soon as
 * matching finishes so the person can see a score before any draft is written. Draft scores stay on each draft.
 */
public record TailorRunResponse(UUID id, UUID postingId, String status, String error, List<MatchRow> matches,
		Scoreboard records, List<DraftView> drafts, Instant createdAt, Instant updatedAt) {
}
