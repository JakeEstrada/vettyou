package com.vettyou.jobs;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Copies a JobPosting JSON-LD block out of a public page. Returns empty when that block has no real description.
 */
final class JsonLdJobs {

	private static final Pattern SCRIPT = Pattern
		.compile("(?is)<script\\b[^>]*type\\s*=\\s*[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>");

	private JsonLdJobs() {
	}

	static String text(String html, JsonMapper json) {
		if (html == null || html.isBlank()) {
			return "";
		}
		Matcher matcher = SCRIPT.matcher(html);
		while (matcher.find()) {
			JsonNode node;
			try {
				node = json.readTree(matcher.group(1).strip());
			}
			catch (RuntimeException ex) {
				continue;
			}
			String found = posting(node);
			if (!found.isEmpty()) {
				return found;
			}
		}
		return "";
	}

	private static String posting(JsonNode node) {
		if (node == null || node.isNull()) {
			return "";
		}
		if (node.isArray()) {
			for (JsonNode item : node) {
				String found = posting(item);
				if (!found.isEmpty()) {
					return found;
				}
			}
			return "";
		}
		if (node.path("@graph").isArray()) {
			String found = posting(node.path("@graph"));
			if (!found.isEmpty()) {
				return found;
			}
		}
		if (!isJob(node.path("@type"))) {
			return "";
		}
		String description = HtmlText.strip(node.path("description").asString(""));
		if (description.length() < 80) {
			return "";
		}
		List<String> lines = new ArrayList<>();
		add(lines, "Title", node.path("title").asString(""));
		add(lines, "Company", organization(node.path("hiringOrganization")));
		add(lines, "Location", place(node.path("jobLocation")));
		add(lines, "Employment type", employment(node.path("employmentType")));
		add(lines, "Compensation", pay(node.path("baseSalary")));
		lines.add(description);
		return String.join("\n", lines).strip();
	}

	private static boolean isJob(JsonNode type) {
		if (type.isArray()) {
			for (JsonNode item : type) {
				if ("JobPosting".equals(item.asString(""))) {
					return true;
				}
			}
			return false;
		}
		return "JobPosting".equals(type.asString(""));
	}

	private static String organization(JsonNode node) {
		if (node.isTextual()) {
			return node.asString("");
		}
		return node.path("name").asString("");
	}

	private static String place(JsonNode node) {
		if (node.isArray() && !node.isEmpty()) {
			return place(node.get(0));
		}
		if (node.isTextual()) {
			return node.asString("");
		}
		JsonNode address = node.path("address");
		if (address.isTextual()) {
			return address.asString("");
		}
		String locality = address.path("addressLocality").asString("").strip();
		String region = address.path("addressRegion").asString("").strip();
		if (locality.isEmpty()) {
			return region;
		}
		return region.isEmpty() ? locality : locality + ", " + region;
	}

	private static String employment(JsonNode node) {
		if (node.isArray()) {
			List<String> values = new ArrayList<>();
			for (JsonNode item : node) {
				String value = item.asString("").strip();
				if (!value.isEmpty()) {
					values.add(value);
				}
			}
			return String.join(", ", values);
		}
		return node.asString("");
	}

	private static String pay(JsonNode node) {
		if (node.isMissingNode() || node.isNull()) {
			return "";
		}
		String currency = node.path("currency").asString("").strip();
		JsonNode value = node.path("value");
		String amount = amount(value);
		if (amount.isEmpty()) {
			return "";
		}
		String unit = value.path("unitText").asString("").strip();
		StringBuilder pay = new StringBuilder();
		if (!currency.isEmpty()) {
			pay.append(currency).append(' ');
		}
		pay.append(amount);
		if (!unit.isEmpty()) {
			pay.append(' ').append(unit);
		}
		return pay.toString().strip();
	}

	private static String amount(JsonNode value) {
		if (value.isNumber()) {
			return value.asString();
		}
		if (value.path("value").isNumber()) {
			return value.path("value").asString();
		}
		boolean min = value.path("minValue").isNumber();
		boolean max = value.path("maxValue").isNumber();
		if (min && max) {
			return value.path("minValue").asString() + "–" + value.path("maxValue").asString();
		}
		if (min) {
			return value.path("minValue").asString();
		}
		if (max) {
			return value.path("maxValue").asString();
		}
		return "";
	}

	private static void add(List<String> lines, String label, String value) {
		String clean = value == null ? "" : value.strip();
		if (!clean.isEmpty()) {
			lines.add(label + ": " + clean);
		}
	}

}
