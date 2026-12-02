package com.vettyou.tailor;

import java.util.List;

public record MatchRow(String id, String group, String text, String quote, String support, String explanation,
		List<CitedLine> evidence, List<VectorHit> nearest) {
}
