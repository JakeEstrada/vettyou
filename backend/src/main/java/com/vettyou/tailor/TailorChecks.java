package com.vettyou.tailor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.vettyou.matching.SourceLine;

/** Checks model JSON against the posting and the saved lines. A failure is retried without rerunning earlier roles. */
final class TailorChecks {

	private static final int MAX_ITEMS = 80;

	private static final Pattern NUMBER = Pattern.compile("\\d+(?:\\.\\d+)?%?");

	private TailorChecks() {
	}

	static List<RequirementItem> requirements(List<RawRequirement> raw, String posting) {
		List<RequirementItem> items = new ArrayList<>();
		for (RawRequirement item : raw) {
			if (items.size() >= MAX_ITEMS) {
				break;
			}
			String group = item.group() == null ? "" : item.group().strip().toLowerCase(Locale.ROOT);
			String text = clean(item.text());
			String quote = clean(item.quote());
			if (!group.equals("required") && !group.equals("preferred") && !group.equals("responsibility")) {
				continue;
			}
			if (text.isEmpty() || quote.isEmpty() || !contains(posting, quote)) {
				continue;
			}
			items.add(new RequirementItem("R" + (items.size() + 1), group, text, quote));
		}
		if (items.isEmpty()) {
			throw new TailorInvalid("No requirement quote was found in the posting.");
		}
		return List.copyOf(items);
	}

	static List<RequirementMatch> matches(List<RawMatch> raw, List<RequirementItem> requirements,
			List<SourceLine> lines) {
		Map<String, SourceLine> byId = index(lines);
		Map<String, RequirementMatch> byRequirement = new LinkedHashMap<>();
		for (RawMatch item : raw) {
			String id = item.requirementId() == null ? "" : item.requirementId().strip();
			if (byRequirement.containsKey(id) || requirements.stream().noneMatch(req -> req.id().equals(id))) {
				continue;
			}
			String support = support(item.support());
			List<CitedLine> evidence = new ArrayList<>();
			if (item.evidence() != null) {
				for (RawCite cite : item.evidence()) {
					SourceLine line = byId.get(cite.sourceId() == null ? "" : cite.sourceId().strip());
					String quoted = clean(cite.text());
					if (line == null || quoted.isEmpty() || !contains(line.text(), quoted)) {
						continue;
					}
					evidence.add(new CitedLine(line.id(), line.text()));
				}
			}
			if (!support.equals("missing") && evidence.isEmpty()) {
				support = "missing";
			}
			if (support.equals("missing")) {
				evidence = List.of();
			}
			String explanation = clean(item.explanation());
			if (explanation.isEmpty()) {
				explanation = "No explanation.";
			}
			if (explanation.length() > 500) {
				explanation = explanation.substring(0, 500).strip();
			}
			byRequirement.put(id, new RequirementMatch(id, support, explanation, List.copyOf(evidence)));
		}
		List<RequirementMatch> matches = new ArrayList<>();
		for (RequirementItem requirement : requirements) {
			matches.add(byRequirement.getOrDefault(requirement.id(),
					new RequirementMatch(requirement.id(), "missing", "Not judged.", List.of())));
		}
		return List.copyOf(matches);
	}

	static List<DraftBullet> bullets(List<RawBullet> raw, List<SourceLine> lines) {
		Map<String, SourceLine> byId = index(lines);
		List<DraftBullet> bullets = new ArrayList<>();
		for (RawBullet item : raw) {
			if (bullets.size() >= 40) {
				break;
			}
			List<String> sourceIds = item.sourceIds() == null ? List.of()
					: item.sourceIds().stream().map(String::strip).filter(byId::containsKey).distinct().toList();
			if (sourceIds.isEmpty()) {
				throw new TailorInvalid("A bullet cites no saved line.");
			}
			List<SourceLine> sources = sourceIds.stream().map(byId::get).toList();
			String employer = clean(item.employer());
			String title = clean(item.title());
			String dates = clean(item.dates());
			factsMatch(sources, employer, title, dates);
			String text = clean(item.text());
			if (text.isEmpty()) {
				throw new TailorInvalid("A bullet is empty.");
			}
			if (text.length() > 600) {
				throw new TailorInvalid("A bullet is longer than 600 characters.");
			}
			numbersComeFrom(text, sources);
			bullets.add(new DraftBullet("B" + (bullets.size() + 1), employer, title, dates, text, sourceIds));
		}
		if (bullets.isEmpty()) {
			throw new TailorInvalid("The draft has no bullets.");
		}
		return List.copyOf(bullets);
	}

	static Review review(List<RawFinding> raw, boolean overlooked, List<DraftBullet> bullets,
			List<RequirementItem> requirements, List<SourceLine> lines) {
		Set<String> bulletIds = bullets.stream().map(DraftBullet::id).collect(java.util.stream.Collectors.toSet());
		Set<String> requirementIds = requirements.stream().map(RequirementItem::id).collect(java.util.stream.Collectors.toSet());
		Map<String, SourceLine> byId = index(lines);
		List<Finding> findings = new ArrayList<>();
		if (raw != null) {
			for (RawFinding item : raw) {
				if (findings.size() >= 40) {
					break;
				}
				String kind = item.kind() == null ? "" : item.kind().strip().toLowerCase(Locale.ROOT);
				if (!kind.equals("unsupported") && !kind.equals("overstated") && !kind.equals("omitted")
						&& !kind.equals("gap")) {
					continue;
				}
				String bulletId = item.bulletId() == null ? "" : item.bulletId().strip();
				if (!bulletId.isEmpty() && !bulletIds.contains(bulletId)) {
					bulletId = "";
				}
				String requirementId = item.requirementId() == null ? "" : item.requirementId().strip();
				if (!requirementId.isEmpty() && !requirementIds.contains(requirementId)) {
					requirementId = "";
				}
				List<String> sourceIds = item.sourceIds() == null ? List.of()
						: item.sourceIds().stream().map(String::strip).filter(byId::containsKey).distinct().toList();
				String correction = clean(item.correction());
				if (correction.isEmpty()) {
					continue;
				}
				if (correction.length() > 500) {
					correction = correction.substring(0, 500).strip();
				}
				findings.add(new Finding("F" + (findings.size() + 1), kind, bulletId, requirementId, sourceIds,
						correction));
			}
		}
		return new Review(List.copyOf(findings), overlooked);
	}

	static List<Finding> actionable(List<Finding> findings) {
		return findings.stream().filter(TailorChecks::actionable).toList();
	}

	private static boolean actionable(Finding finding) {
		if (finding.kind().equals("gap")) {
			return false;
		}
		if (finding.kind().equals("omitted")) {
			return !finding.sourceIds().isEmpty();
		}
		return finding.kind().equals("unsupported") || finding.kind().equals("overstated");
	}

	private static void factsMatch(List<SourceLine> sources, String employer, String title, String dates) {
		List<SourceLine> jobs = sources.stream().filter(line -> line.kind().equals("job")).toList();
		List<SourceLine> checked = jobs.isEmpty() ? sources : jobs;
		SourceLine first = checked.get(0);
		boolean same = checked.stream()
			.allMatch(line -> line.employer().equals(first.employer()) && line.title().equals(first.title())
					&& line.dates().equals(first.dates()));
		if (!same || !employer.equals(first.employer()) || !title.equals(first.title()) || !dates.equals(first.dates())) {
			throw new TailorInvalid("A bullet changes the employer, title, or dates of its source.");
		}
	}

	private static void numbersComeFrom(String text, List<SourceLine> sources) {
		String haystack = String.join("\n", sources.stream().map(SourceLine::text).toList());
		Matcher matcher = NUMBER.matcher(text);
		while (matcher.find()) {
			if (!haystack.contains(matcher.group())) {
				throw new TailorInvalid("A bullet uses a number that is not in the cited lines.");
			}
		}
	}

	private static Map<String, SourceLine> index(List<SourceLine> lines) {
		Map<String, SourceLine> byId = new LinkedHashMap<>();
		for (SourceLine line : lines) {
			byId.put(line.id(), line);
		}
		return byId;
	}

	private static String support(String value) {
		String support = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
		if (support.equals("supported") || support.equals("partial") || support.equals("missing")) {
			return support;
		}
		return "missing";
	}

	static String clean(String value) {
		return value == null ? "" : value.replaceAll("\\s+", " ").strip();
	}

	static boolean contains(String haystack, String needle) {
		return normalize(haystack).contains(normalize(needle));
	}

	private static String normalize(String value) {
		return clean(value).toLowerCase(Locale.ROOT).replace('’', '\'').replace('“', '"').replace('”', '"');
	}

	record RawRequirement(String group, String text, String quote) {
	}

	record RawCite(String sourceId, String text) {
	}

	record RawMatch(String requirementId, String support, String explanation, List<RawCite> evidence) {
	}

	record RawBullet(String employer, String title, String dates, String text, List<String> sourceIds) {
	}

	record RawFinding(String kind, String bulletId, String requirementId, List<String> sourceIds, String correction) {
	}

}
