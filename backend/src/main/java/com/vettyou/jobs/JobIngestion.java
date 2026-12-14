package com.vettyou.jobs;

import org.springframework.stereotype.Service;

/** Fetches a job URL before a database transaction starts, then stores the text through {@link JobService}. */
@Service
public class JobIngestion {

	private final JobUrlFetcher fetcher;

	private final JobService jobs;

	public JobIngestion(JobUrlFetcher fetcher, JobService jobs) {
		this.fetcher = fetcher;
		this.jobs = jobs;
	}

	public JobImport importUrl(java.util.UUID userId, String url) {
		JobLink link = JobUrls.parse(url);
		JobUrlFetcher.Retrieval retrieval = fetcher.retrieve(link);
		if (retrieval.paste()) {
			return JobImport.paste(link, retrieval.message());
		}
		return jobs.saveFetched(userId, link, retrieval);
	}

}
