package com.vettyou.tailor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TailorRunResponse(UUID id, UUID postingId, String status, String error, List<MatchRow> matches,
		List<DraftView> drafts, Instant createdAt, Instant updatedAt) {
}
