package com.vettyou.jobs;

import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;

/** Text copied from a Lever posting API response. Empty when the description is missing. */
final class LeverJobs {

	private LeverJobs() {
	}

	static String text(JsonNode job) {
		String description = job.path("descriptionPlain").asString("").strip();
		if (description.isEmpty()) {
			description = HtmlText.strip(job.path("description").asString(""));
		}
		StringBuilder body = new StringBuilder();
		for (JsonNode list : job.path("lists")) {
			String heading = list.path("text").asString("").strip();
			String items = HtmlText.strip(list.path("content").asString(""));
			if (heading.isEmpty() && items.isEmpty()) {
				continue;
			}
			if (!body.isEmpty()) {
				body.append("\n\n");
			}
			if (!heading.isEmpty()) {
				body.append(heading).append('\n');
			}
			body.append(items);
		}
		String extra = body.toString().strip();
		String content = extra.isEmpty() ? description : description + "\n\n" + extra;
		if (content.length() < 80) {
			return "";
		}
		List<String> lines = new ArrayList<>();
		add(lines, "Title", job.path("text").asString(""));
		add(lines, "Location", job.path("categories").path("location").asString(""));
		add(lines, "Employment type", job.path("categories").path("commitment").asString(""));
		lines.add(content.strip());
		return String.join("\n", lines).strip();
	}

	private static void add(List<String> lines, String label, String value) {
		String clean = value == null ? "" : value.strip();
		if (!clean.isEmpty()) {
			lines.add(label + ": " + clean);
		}
	}

}
