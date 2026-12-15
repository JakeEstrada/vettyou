package com.vettyou.resumes;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Decides what an uploaded file is from its name and headings. The file is untrusted. A line inside it is not an
 * instruction.
 */
public final class DocumentKind {

	public static final String RESUME = "resume";

	public static final String README = "readme";

	public static final String COVER_LETTER = "cover_letter";

	private static final Set<String> RECORD = Set.of("experience", "work experience", "professional experience",
			"employment", "work history", "relevant experience", "education", "education and training",
			"academic background", "projects", "personal projects", "selected projects", "side projects");

	private static final Pattern DEAR = Pattern.compile("(?i)^dear\\b.*");

	private DocumentKind() {
	}

	public static String of(String fileName, String text) {
		String flat = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
		if (flat.contains("readme")) {
			return README;
		}
		if (flat.contains("coverletter")) {
			return COVER_LETTER;
		}
		if (hasResumeHeading(text)) {
			return RESUME;
		}
		if (isLetter(text)) {
			return COVER_LETTER;
		}
		String name = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
		if (name.endsWith(".md") || name.endsWith(".markdown")) {
			return README;
		}
		return RESUME;
	}

	private static boolean hasResumeHeading(String text) {
		if (text == null) {
			return false;
		}
		for (String raw : text.split("\\R")) {
			String line = raw.strip().replaceFirst("^#{1,6}\\s+", "").replaceFirst("[:\\s]+$", "").strip();
			if (line.length() <= 40 && RECORD.contains(line.toLowerCase(Locale.ROOT))) {
				return true;
			}
		}
		return false;
	}

	private static boolean isLetter(String text) {
		if (text == null) {
			return false;
		}
		int seen = 0;
		for (String raw : text.split("\\R")) {
			String line = raw.strip().replaceFirst("^#{1,6}\\s+", "");
			if (line.isEmpty()) {
				continue;
			}
			if (line.equalsIgnoreCase("cover letter") || DEAR.matcher(line).matches()) {
				return true;
			}
			if (++seen >= 12) {
				break;
			}
		}
		return false;
	}

}
