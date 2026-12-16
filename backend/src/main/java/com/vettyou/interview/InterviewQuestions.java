package com.vettyou.interview;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.vettyou.matching.RequirementMatch;
import com.vettyou.tailor.Gap;
import com.vettyou.tailor.GapAnalyzer;
import com.vettyou.tailor.RequirementItem;

/** Questions for partial and missing requirements. The wording is fixed. Nothing here is treated as evidence. */
public final class InterviewQuestions {

	private InterviewQuestions() {
	}

	public record Ask(String requirementId, String requirementText, String support, String question) {
	}

	public static List<Ask> fromJob(List<RequirementMatch> requirements) {
		List<Ask> asks = new ArrayList<>();
		if (requirements == null) {
			return List.of();
		}
		for (RequirementMatch requirement : requirements) {
			String support = switch (requirement.status() == null ? "" : requirement.status()) {
				case "partial" -> "partial";
				case "not_shown" -> "missing";
				default -> null;
			};
			if (support == null || requirement.id() == null) {
				continue;
			}
			String text = text(requirement.quote(), requirement.skill());
			asks.add(new Ask(requirement.id().toString(), text, support, question(text, support)));
		}
		return List.copyOf(asks);
	}

	public static List<Ask> fromTailor(List<RequirementItem> items, List<com.vettyou.tailor.RequirementMatch> matches) {
		Map<String, RequirementItem> byId = new LinkedHashMap<>();
		if (items != null) {
			for (RequirementItem item : items) {
				byId.putIfAbsent(item.id(), item);
			}
		}
		List<Ask> asks = new ArrayList<>();
		for (Gap gap : GapAnalyzer.analyze(items, matches)) {
			RequirementItem item = byId.get(gap.requirementId());
			String text = item == null ? gap.requirementId() : text(item.quote(), item.text());
			asks.add(new Ask(gap.requirementId(), text, gap.support(), question(text, gap.support())));
		}
		return List.copyOf(asks);
	}

	/** Tailor gaps win when a requirement id is shared. Job-match gaps fill in the rest. */
	public static List<Ask> combine(List<Ask> tailor, List<Ask> job) {
		Map<String, Ask> byId = new LinkedHashMap<>();
		for (Ask ask : tailor) {
			byId.putIfAbsent(ask.requirementId(), ask);
		}
		for (Ask ask : job) {
			byId.putIfAbsent(ask.requirementId(), ask);
		}
		return List.copyOf(byId.values());
	}

	public static String question(String quote, String support) {
		String shown = quote == null ? "" : quote.strip().replaceAll("\\s+", " ");
		if (shown.length() > 400) {
			shown = shown.substring(0, 400).strip() + "…";
		}
		String cover = "partial".equals(support)
				? "Your saved record only partly covers that."
				: "That work is not in your saved record.";
		return "The posting says \"" + shown + "\". " + cover
				+ " If you have done related work, describe it in your own words. "
				+ "Saving an answer adds it to your record. An answer marked theoretical does not raise your Vettyou estimate.";
	}

	private static String text(String quote, String fallback) {
		if (quote != null && !quote.isBlank()) {
			return quote.strip();
		}
		return fallback == null ? "" : fallback.strip();
	}

}
