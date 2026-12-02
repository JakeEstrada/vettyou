package com.vettyou.tailor;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Vettyou's own estimate for this run. One requirement earns one score, however many times a word is repeated. */
public final class TailorScore {

	private TailorScore() {
	}

	public static Scoreboard records(List<RequirementItem> requirements, List<RequirementMatch> matches) {
		return score(requirements, matches, (requirement, match) -> points(match.support()));
	}

	public static Scoreboard draft(List<RequirementItem> requirements, List<RequirementMatch> matches,
			List<DraftBullet> bullets, List<Finding> findings) {
		Set<String> blocked = new HashSet<>();
		for (Finding finding : findings) {
			if (finding.kind().equals("unsupported") && !finding.bulletId().isEmpty()) {
				blocked.add(finding.bulletId() + "|" + finding.requirementId());
				if (finding.requirementId().isEmpty()) {
					blocked.add(finding.bulletId() + "|*");
				}
			}
		}
		return score(requirements, matches, (requirement, match) -> {
			if (points(match.support()) == 0) {
				return 0d;
			}
			Set<String> sources = match.evidence().stream().map(CitedLine::sourceId).collect(Collectors.toSet());
			boolean shown = bullets.stream().anyMatch(bullet -> cites(bullet, sources) && !blocked(bullet, requirement, blocked));
			return shown ? points(match.support()) : 0;
		});
	}

	private static boolean cites(DraftBullet bullet, Set<String> sources) {
		return bullet.sourceIds().stream().anyMatch(sources::contains);
	}

	private static boolean blocked(DraftBullet bullet, RequirementItem requirement, Set<String> blocked) {
		return blocked.contains(bullet.id() + "|" + requirement.id()) || blocked.contains(bullet.id() + "|*");
	}

	private static Scoreboard score(List<RequirementItem> requirements, List<RequirementMatch> matches,
			java.util.function.BiFunction<RequirementItem, RequirementMatch, Double> pointsFor) {
		Map<String, RequirementMatch> byId = matches.stream()
			.collect(Collectors.toMap(RequirementMatch::requirementId, Function.identity(), (left, right) -> left));
		return new Scoreboard(category(requirements, byId, "required", pointsFor),
				category(requirements, byId, "preferred", pointsFor));
	}

	private static Coverage category(List<RequirementItem> requirements, Map<String, RequirementMatch> byId, String group,
			java.util.function.BiFunction<RequirementItem, RequirementMatch, Double> pointsFor) {
		int supported = 0;
		int partial = 0;
		int missing = 0;
		double earned = 0;
		int possibleCount = 0;
		for (RequirementItem requirement : requirements) {
			if (!requirement.group().equals(group)) {
				continue;
			}
			possibleCount++;
			RequirementMatch match = byId.getOrDefault(requirement.id(),
					new RequirementMatch(requirement.id(), "missing", "", List.of()));
			double credit = pointsFor.apply(requirement, match);
			if (credit == 1) {
				supported++;
			}
			else if (credit == 0.5) {
				partial++;
			}
			else {
				missing++;
			}
			earned += credit;
		}
		if (possibleCount == 0) {
			return new Coverage(0, 0, 0, null, null);
		}
		return new Coverage(supported, partial, missing, earned, (double) possibleCount);
	}

	private static double points(String support) {
		if ("supported".equals(support)) {
			return 1;
		}
		if ("partial".equals(support)) {
			return 0.5;
		}
		return 0;
	}

}
