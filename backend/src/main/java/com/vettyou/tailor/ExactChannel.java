package com.vettyou.tailor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.vettyou.matching.SourceLine;
import com.vettyou.tailor.HybridRanker.Item;

/** Lines that contain a named tool from the query. JavaScript does not satisfy Java. */
public final class ExactChannel {

	private ExactChannel() {
	}

	public static List<Item> matches(String query, List<SourceLine> lines) {
		List<String> tokens = ExactTokens.find(query);
		if (tokens.isEmpty() || lines == null || lines.isEmpty()) {
			return List.of();
		}
		List<Item> hits = new ArrayList<>();
		for (SourceLine line : lines) {
			List<String> matched = tokens.stream().filter(token -> ExactTokens.contains(line.text(), token)).toList();
			if (!matched.isEmpty()) {
				hits.add(new Item(line.id(), line.text(), "exact token " + String.join(", ", matched), -1));
			}
		}
		hits.sort(Comparator.comparingInt((Item item) -> -item.reason().length()));
		return List.copyOf(hits);
	}

	/** A named tool in the query drops a hit that does not contain one of those tools. */
	public static boolean keeps(String query, String text) {
		List<String> tokens = ExactTokens.find(query);
		if (tokens.isEmpty()) {
			return true;
		}
		return tokens.stream().anyMatch(token -> ExactTokens.contains(text, token));
	}

}
