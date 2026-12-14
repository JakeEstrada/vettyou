package com.vettyou.tailor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A third score, version {@code compat-1}. It does not replace the tailor coverage score or the direct/transferable
 * match score. Unverified judgments and eligibility notes are listed beside the number and are not averaged in.
 * The number is a Vettyou compatibility estimate, not a hiring probability and not an employer ATS score.
 */
public final class CompatibilityScore {

	public static final String VERSION = "compat-1";

	private CompatibilityScore() {
	}

	public record Credit(String requirementId, String category, String judgment) {
	}

	public record Result(String version, Double score, Map<String, Double> coverage, List<String> excluded) {
	}

	public static Result score(Map<String, Integer> weights, List<Credit> credits) {
		Map<String, Integer> active = new LinkedHashMap<>();
		if (weights != null) {
			weights.forEach((category, weight) -> {
				if (category != null && weight != null && weight > 0) {
					active.put(category, weight);
				}
			});
		}
		Map<String, LinkedHashMap<String, Double>> points = new LinkedHashMap<>();
		List<String> excluded = new ArrayList<>();
		if (credits != null) {
			for (Credit credit : credits) {
				if (credit == null || credit.requirementId() == null || credit.requirementId().isBlank()) {
					continue;
				}
				String judgment = credit.judgment() == null ? "" : credit.judgment().strip().toLowerCase(Locale.ROOT);
				String category = credit.category() == null ? "" : credit.category();
				if ("unverified".equals(judgment) || "eligibility".equals(judgment) || "eligibility".equals(category)) {
					excluded.add(credit.requirementId());
					continue;
				}
				if (!active.containsKey(category)) {
					continue;
				}
				Double value = points(judgment);
				if (value == null) {
					excluded.add(credit.requirementId());
					continue;
				}
				points.computeIfAbsent(category, key -> new LinkedHashMap<>()).putIfAbsent(credit.requirementId(), value);
			}
		}
		double weighted = 0;
		double possible = 0;
		Map<String, Double> coverage = new LinkedHashMap<>();
		for (Map.Entry<String, Integer> entry : active.entrySet()) {
			Map<String, Double> rows = points.get(entry.getKey());
			if (rows == null || rows.isEmpty()) {
				continue;
			}
			double mean = rows.values().stream().mapToDouble(Double::doubleValue).average().orElse(0);
			coverage.put(entry.getKey(), mean);
			weighted += entry.getValue() * mean;
			possible += entry.getValue();
		}
		Double score = possible == 0 ? null : weighted / possible;
		return new Result(VERSION, score, Map.copyOf(coverage), List.copyOf(excluded));
	}

	private static Double points(String judgment) {
		return switch (judgment) {
			case "direct", "supported" -> 1d;
			case "transferable", "partial", "academic" -> 0.5d;
			case "missing" -> 0d;
			default -> null;
		};
	}

}
