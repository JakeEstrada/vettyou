package com.vettyou.jobs;

import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;

/** Text copied from a Greenhouse job API response. Empty when the description is missing. */
final class GreenhouseJobs {

	private GreenhouseJobs() {
	}

	static String text(JsonNode job) {
		String content = HtmlText.strip(job.path("content").asString(""));
		if (content.length() < 80) {
			return "";
		}
		List<String> lines = new ArrayList<>();
		add(lines, "Title", job.path("title").asString(""));
		add(lines, "Location", job.path("location").path("name").asString(""));
		lines.add(content);
		return String.join("\n", lines).strip();
	}

	private static void add(List<String> lines, String label, String value) {
		String clean = value == null ? "" : value.strip();
		if (!clean.isEmpty()) {
			lines.add(label + ": " + clean);
		}
	}

}
