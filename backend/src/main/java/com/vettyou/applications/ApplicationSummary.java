package com.vettyou.applications;

import java.util.Map;

/**
 * Counts of statuses this account saved. {@code rejectionRate} is rejected divided by answered statuses, as a whole
 * percent. Draft, applied, and no reply are not answered. The note is a label, not a cause.
 */
public record ApplicationSummary(Map<String, Integer> counts, int unanswered, Integer rejectionRate, String note) {

	static final String NOTE = "These are counts of statuses you saved. Unanswered applications are not in the rejection rate. The counts do not show why an employer decided.";

}
