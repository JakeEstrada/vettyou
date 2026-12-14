package com.vettyou.tailor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Partial and missing requirements. A gap stays a gap. It is not sent to the writer as a fact. */
public final class GapAnalyzer {

	private GapAnalyzer() {
	}

	public static List<Gap> analyze(List<RequirementItem> requirements, List<RequirementMatch> matches) {
		Map<String, RequirementMatch> byId = new LinkedHashMap<>();
		if (matches != null) {
			for (RequirementMatch match : matches) {
				byId.putIfAbsent(match.requirementId(), match);
			}
		}
		List<Gap> gaps = new ArrayList<>();
		if (requirements == null) {
			return List.of();
		}
		for (RequirementItem requirement : requirements) {
			RequirementMatch match = byId.get(requirement.id());
			String support = match == null ? "missing" : match.support();
			if ("partial".equals(support) || "missing".equals(support)) {
				gaps.add(new Gap(requirement.id(), support));
			}
		}
		return List.copyOf(gaps);
	}

}
