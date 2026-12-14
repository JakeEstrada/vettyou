package com.vettyou.matching;

import java.util.UUID;

/**
 * One line of the person's saved record, with the employer, title, and dates that belong to it. A tailored draft may
 * cite the line. It may not change those three facts.
 */
public record SourceLine(String id, String kind, String employer, String title, String dates, String text,
		boolean heading, UUID sourceId, String setting) {

	public SourceLine {
		if (setting == null || setting.isBlank()) {
			setting = "professional";
		}
	}

	public SourceLine(String id, String kind, String employer, String title, String dates, String text, boolean heading,
			UUID sourceId) {
		this(id, kind, employer, title, dates, text, heading, sourceId, "professional");
	}

	public SourceLine(String id, String kind, String employer, String title, String dates, String text, boolean heading) {
		this(id, kind, employer, title, dates, text, heading, null, "professional");
	}

}
