package com.vettyou.mail;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class MailRules {

	static final String CLASSIFIER = "rules-1";

	static final String MANUAL = "manual";

	private static final Set<String> CORRECTABLE = Set.of("applied", "rejected", "moving_forward", "interview", "offer",
			"assessment", "scheduling", "unknown");

	private static final Set<String> STATUSES = Set.of("applied", "rejected", "moving_forward", "interview", "offer");

	private static final List<Rule> RULES = List.of(
			new Rule("rejected", List.of("we chose another candidate", "other candidate", "another candidate",
					"not moving forward", "will not be moving forward", "won't be moving forward", "not selected",
					"position has been filled", "we regret to", "unfortunately", "after careful consideration",
					"decided not to move forward", "not a match for this role", "will not be proceeding")),
			new Rule("offer", List.of("pleased to offer", "offer you the role", "job offer", "offer of employment")),
			new Rule("interview", List.of("interview is confirmed", "interview scheduled", "phone screen",
					"schedule an interview", "invite you to interview", "for your interview")),
			new Rule("assessment", List.of("complete the assessment", "complete your assessment", "skills assessment",
					"assessment link")),
			new Rule("scheduling", List.of("select a time", "choose a time", "available times", "schedule a time")),
			new Rule("moving_forward", List.of("next steps in the process", "move forward with your application",
					"would like to schedule", "advance in the process")),
			new Rule("applied", List.of("thank you for applying", "thanks for applying", "thank you for your application",
					"we received your application", "application has been received", "application received",
					"successfully submitted your application")));

	private MailRules() {
	}

	static Label label(String subject, String snippet) {
		String text = ((subject == null ? "" : subject) + "\n" + (snippet == null ? "" : snippet)).toLowerCase(Locale.ROOT);
		for (Rule rule : RULES) {
			for (String phrase : rule.phrases) {
				int at = text.indexOf(phrase);
				if (at >= 0) {
					return new Label(rule.category, quote(subject, snippet, phrase), "high");
				}
			}
		}
		return new Label("unknown", "", "none");
	}

	/** An application status, or blank when the label must not change one. */
	static String statusOf(String category) {
		return STATUSES.contains(category) ? category : "";
	}

	static boolean correctable(String category) {
		return category != null && CORRECTABLE.contains(category);
	}

	private static String quote(String subject, String snippet, String phrase) {
		String body = snippet == null || snippet.isBlank() ? subject : snippet;
		if (body == null) {
			return phrase;
		}
		Matcher sentence = Pattern.compile("(?i)[^.!?\\n]*" + Pattern.quote(phrase) + "[^.!?\\n]*[.!?]?")
			.matcher(body);
		if (sentence.find()) {
			return sentence.group().strip();
		}
		int at = body.toLowerCase(Locale.ROOT).indexOf(phrase);
		if (at < 0) {
			return phrase;
		}
		int start = Math.max(0, at - 40);
		int end = Math.min(body.length(), at + phrase.length() + 80);
		return body.substring(start, end).strip();
	}

	record Label(String category, String quote, String confidence) {

		Label(String category, String quote) {
			this(category, quote, "unknown".equals(category) ? "none" : "high");
		}
	}

	private record Rule(String category, List<String> phrases) {
	}

}
