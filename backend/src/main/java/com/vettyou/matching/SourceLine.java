package com.vettyou.matching;

/**
 * One line of the person's saved record, with the employer, title, and dates that belong to it. A tailored draft may
 * cite the line. It may not change those three facts.
 */
public record SourceLine(String id, String kind, String employer, String title, String dates, String text,
		boolean heading) {
}
