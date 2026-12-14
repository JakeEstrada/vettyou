package com.vettyou.jobs;

/** Result of a URL import. {@code posting} is absent when the description still has to be pasted. */
public record JobImport(
		String outcome,
		JobPostingSummary posting,
		boolean duplicate,
		int postingVersion,
		String provider,
		String sourceUrl,
		String canonicalUrl,
		String externalJobId,
		String message) {

	static JobImport reading(JobPosting posting) {
		return of("reading", posting, false, "");
	}

	static JobImport duplicate(JobPosting posting) {
		return of("duplicate", posting, true, "This posting is already saved.");
	}

	static JobImport paste(JobLink link, String message) {
		return new JobImport("paste_required", null, false, 0, link.provider(), link.sourceUrl(), link.canonical(),
				link.externalJobId(), message);
	}

	private static JobImport of(String outcome, JobPosting posting, boolean duplicate, String message) {
		return new JobImport(outcome, JobPostingSummary.from(posting), duplicate, posting.getPostingVersion(),
				posting.getProvider(), posting.getSourceUrl(), posting.getCanonicalUrl(), posting.getExternalJobId(),
				message);
	}

}
