package com.vettyou.tailor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reciprocal rank fusion. A line that several channels agree on rises. Rank starts at 1. */
public final class HybridRanker {

	private HybridRanker() {
	}

	public record Item(String id, String text, String reason, double distance) {
	}

	public static List<Item> fuse(List<List<Item>> channels, int k, int limit) {
		Map<String, Double> scores = new LinkedHashMap<>();
		Map<String, Item> chosen = new LinkedHashMap<>();
		Map<String, List<String>> reasons = new LinkedHashMap<>();
		int safeK = Math.max(1, k);
		for (List<Item> channel : channels) {
			int rank = 1;
			for (Item item : channel) {
				if (item.text() == null || item.text().isBlank() || reasons.getOrDefault(item.text(), List.of()).contains(item.reason())) {
					continue;
				}
				scores.merge(item.text(), 1d / (safeK + rank), Double::sum);
				chosen.merge(item.text(), item, HybridRanker::prefer);
				reasons.computeIfAbsent(item.text(), key -> new ArrayList<>()).add(item.reason());
				rank++;
			}
		}
		return scores.entrySet().stream()
			.sorted(Comparator.<Map.Entry<String, Double>>comparingDouble(Map.Entry::getValue).reversed())
			.limit(Math.max(1, limit))
			.map(entry -> {
				Item item = chosen.get(entry.getKey());
				return new Item(item.id(), item.text(), String.join("; ", reasons.get(entry.getKey())), item.distance());
			})
			.toList();
	}

	private static Item prefer(Item left, Item right) {
		if (left.distance() < 0 && right.distance() >= 0) {
			return right;
		}
		if (right.distance() < 0) {
			return left;
		}
		return left.distance() <= right.distance() ? left : right;
	}

}
