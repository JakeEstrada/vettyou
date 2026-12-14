package com.vettyou.jobs;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Markdown assembled from the saved posting and its quoted requirements. A heading is omitted when the posting did
 * not state it.
 */
final class PostingMarkdown {

	private static final Pattern LOCATION = Pattern.compile("(?im)^\\s*location\\s*:\\s*(.{1,160})$");

	private static final Pattern EMPLOYMENT = Pattern
		.compile("(?im)^\\s*(?:employment type|job type|type)\\s*:\\s*(.{1,80})$");

	private static final Pattern TRAVEL = Pattern.compile("(?i)\\btravel\\b");

	private PostingMarkdown() {
	}

	record Item(String skill, String kind, String importance, String category, String quote) {
	}

	static String write(String title, String company, String body, String sourceUrl, List<Item> items) {
		String safeBody = body == null ? "" : body;
		StringBuilder markdown = new StringBuilder();
		markdown.append("# ").append(title == null || title.isBlank() ? "Job posting" : title.strip()).append("\n\n");
		field(markdown, "Company", company);
		field(markdown, "Location", labeled(LOCATION, safeBody));
		field(markdown, "Compensation", PostingCopy.pay(safeBody));
		field(markdown, "Employment type", labeled(EMPLOYMENT, safeBody));
		field(markdown, "Original URL", sourceUrl);
		overview(markdown, safeBody);
		quotes(markdown, "Responsibilities", items, "responsibility", null);
		quotes(markdown, "Required qualifications", items, "qualification", "required");
		quotes(markdown, "Preferred qualifications", items, "qualification", "preferred");
		skills(markdown, items);
		quotes(markdown, "Education", items, null, null, "education");
		quotes(markdown, "Experience", items, null, null, "experience");
		quotes(markdown, "Certifications", items, null, null, "credential");
		travel(markdown, items);
		markdown.append("\nThe exact saved posting is the job.md download. A section appears here only when that text states it.\n");
		return markdown.toString();
	}

	private static void overview(StringBuilder markdown, String body) {
		int blank = body.indexOf("\n\n");
		if (blank < 0) {
			return;
		}
		String first = body.substring(0, blank).strip();
		if (first.isEmpty() || first.length() > 800) {
			return;
		}
		markdown.append("## Role overview\n\n").append(first).append("\n\n");
	}

	private static void quotes(StringBuilder markdown, String heading, List<Item> items, String kind, String importance) {
		quotes(markdown, heading, items, kind, importance, null);
	}

	private static void quotes(StringBuilder markdown, String heading, List<Item> items, String kind, String importance,
			String category) {
		List<Item> matched = new ArrayList<>();
		for (Item item : items) {
			if (kind != null && !kind.equals(item.kind())) {
				continue;
			}
			if (importance != null && !importance.equals(item.importance())) {
				continue;
			}
			if (category != null && !category.equals(item.category())) {
				continue;
			}
			if (category == null && ("education".equals(item.category()) || "experience".equals(item.category())
					|| "credential".equals(item.category()))) {
				continue;
			}
			if (item.quote() == null || item.quote().isBlank()) {
				continue;
			}
			matched.add(item);
		}
		if (matched.isEmpty()) {
			return;
		}
		markdown.append("## ").append(heading).append("\n\n");
		for (Item item : matched) {
			markdown.append("- ").append(item.skill().strip()).append(" — \"").append(item.quote().strip()).append("\"\n");
		}
		markdown.append('\n');
	}

	private static void skills(StringBuilder markdown, List<Item> items) {
		List<Item> skills = new ArrayList<>();
		for (Item item : items) {
			if (item.category() != null && switch (item.category()) {
				case "language", "framework", "database", "platform", "tool" -> true;
				default -> false;
			}) {
				skills.add(item);
			}
		}
		if (skills.isEmpty()) {
			return;
		}
		markdown.append("## Technical skills\n\n");
		for (Item item : skills) {
			markdown.append("- ").append(item.skill().strip()).append(" — \"").append(item.quote().strip()).append("\"\n");
		}
		markdown.append('\n');
	}

	private static void travel(StringBuilder markdown, List<Item> items) {
		List<Item> travel = items.stream()
			.filter(item -> item.quote() != null && TRAVEL.matcher(item.quote()).find())
			.toList();
		if (travel.isEmpty()) {
			return;
		}
		markdown.append("## Travel requirements\n\n");
		for (Item item : travel) {
			markdown.append("- \"").append(item.quote().strip()).append("\"\n");
		}
		markdown.append('\n');
	}

	private static void field(StringBuilder markdown, String label, String value) {
		if (value != null && !value.isBlank()) {
			markdown.append("**").append(label).append(":** ").append(value.strip()).append("\n\n");
		}
	}

	private static String labeled(Pattern pattern, String body) {
		Matcher matcher = pattern.matcher(body);
		if (!matcher.find()) {
			return "";
		}
		return matcher.group(1).strip();
	}

	static String employmentType(String body) {
		return labeled(EMPLOYMENT, body == null ? "" : body);
	}

}
