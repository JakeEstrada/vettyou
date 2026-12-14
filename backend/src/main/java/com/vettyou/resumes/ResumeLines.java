package com.vettyou.resumes;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import com.vettyou.common.LineText;

/** Sentences from an uploaded resume that are long enough to review. Headings are not evidence. */
public final class ResumeLines {

	private static final int MIN_WORDS = 6;

	private static final int MAX_LINES = 40;

	private static final Pattern SECTION = Pattern.compile(
			"experience|work experience|professional experience|employment|education|projects|project experience|skills|technical skills|summary|professional summary|objective|certifications|licenses|references|contact|awards|publications|volunteer|volunteering|activities|highlights");

	private ResumeLines() {
	}

	public static List<String> split(String text) {
		List<String> lines = new ArrayList<>();
		Set<String> seen = new LinkedHashSet<>();
		if (text == null || text.isBlank()) {
			return lines;
		}
		for (String raw : text.split("\\R")) {
			String stripped = raw.strip().replaceFirst("^#{1,6}\\s+", "").replaceFirst("^([-*•]|\\d+[.)])\\s+", "");
			String normalized = LineText.normalize(stripped);
			if (normalized.isEmpty() || normalized.split(" ").length < MIN_WORDS) {
				continue;
			}
			if (SECTION.matcher(normalized.toLowerCase(Locale.ROOT)).matches()) {
				continue;
			}
			if (seen.add(normalized.toLowerCase(Locale.ROOT))) {
				lines.add(normalized);
			}
			if (lines.size() >= MAX_LINES) {
				break;
			}
		}
		return List.copyOf(lines);
	}

}
