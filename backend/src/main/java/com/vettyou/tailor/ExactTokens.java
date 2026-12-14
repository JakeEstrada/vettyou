package com.vettyou.tailor;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Named tools that collide if a search only looks for letters. JavaScript is not Java. C++ and C# are not C.
 * A blank query matches nothing. This list does not decide anyone's profession.
 */
public final class ExactTokens {

	private static final List<String> NAMED = List.of(
			"JavaScript", "TypeScript", "Node.js", "Spring Boot", "PostgreSQL", "Kubernetes", "Docker", "C++", "C#",
			".NET", "Java", "C");

	private ExactTokens() {
	}

	public static List<String> find(String text) {
		List<String> found = new ArrayList<>();
		for (String token : NAMED) {
			if (contains(text, token)) {
				found.add(token);
			}
		}
		return List.copyOf(found);
	}

	public static boolean contains(String text, String token) {
		if (text == null || text.isBlank() || token == null || token.isBlank()) {
			return false;
		}
		return Pattern.compile(boundary(token), Pattern.CASE_INSENSITIVE).matcher(text).find();
	}

	private static String boundary(String token) {
		if ("C".equalsIgnoreCase(token)) {
			return "(?<![A-Za-z0-9])C(?![A-Za-z0-9+#])";
		}
		return "(?<![A-Za-z0-9])" + Pattern.quote(token) + "(?![A-Za-z0-9])";
	}

}
