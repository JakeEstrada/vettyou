package com.vettyou.knowledge;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import com.vettyou.common.InvalidFieldsException;

/**
 * Technology names are taken from the person's own text. The list below only separates names that collide, such as
 * JavaScript and Java. A blank field does not invent a profession. Any other term is kept when the person types it and
 * it appears in their text.
 */
public final class TechnologyNames {

	static final List<String> LEXICON = List.of(
			"JavaScript", "TypeScript", "Node.js", "PostgreSQL", "Spring Boot", "C++", "C#", ".NET",
			"Kubernetes", "Docker", "Python", "Java", "React", "Angular", "SQL", "Git");

	private TechnologyNames() {
	}

	public static List<String> from(String text, String requested) {
		String body = text == null ? "" : text;
		if (requested == null || requested.isBlank()) {
			return scan(body);
		}
		List<String> names = new ArrayList<>();
		for (String raw : requested.split(",")) {
			String name = raw.strip();
			if (name.isEmpty()) {
				continue;
			}
			if (!contains(body, name)) {
				throw new InvalidFieldsException("technologies", name + " does not appear in the text.");
			}
			if (!names.contains(canonical(name))) {
				names.add(canonical(name));
			}
		}
		return List.copyOf(names);
	}

	public static String join(List<String> names) {
		return String.join(", ", names);
	}

	private static List<String> scan(String text) {
		Set<String> found = new LinkedHashSet<>();
		for (String name : LEXICON) {
			if (contains(text, name)) {
				found.add(name);
			}
		}
		return List.copyOf(found);
	}

	static boolean contains(String text, String term) {
		String pattern = "(?<![A-Za-z0-9])" + Pattern.quote(term) + "(?![A-Za-z0-9+#])";
		return Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(text).find();
	}

	private static String canonical(String name) {
		for (String known : LEXICON) {
			if (known.equalsIgnoreCase(name)) {
				return known;
			}
		}
		return name.strip();
	}

}
