package com.vettyou.tailor;

import java.time.Instant;
import java.util.List;

public record DraftView(int version, String origin, List<DraftBullet> bullets, List<Finding> findings,
		Scoreboard records, Scoreboard draft, Instant createdAt) {
}
