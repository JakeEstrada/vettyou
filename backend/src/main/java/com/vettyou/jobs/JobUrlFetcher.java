package com.vettyou.jobs;

import java.net.URI;

import org.springframework.stereotype.Service;

import com.vettyou.common.InvalidFieldsException;

import tools.jackson.databind.json.JsonMapper;

/** Reads a permitted job URL into text, or explains that the description has to be pasted. */
@Service
public class JobUrlFetcher {

	private final JobPageClient pages;

	private final JobUrlPolicy policy;

	private final JsonMapper json;

	public JobUrlFetcher(JobPageClient pages, JobUrlPolicy policy, JsonMapper json) {
		this.pages = pages;
		this.policy = policy;
		this.json = json;
	}

	public Retrieval retrieve(JobLink link) {
		if (link.restricted()) {
			return Retrieval.paste(restricted(link.provider()));
		}
		if (link.externalJobId().isEmpty() && (JobUrls.GREENHOUSE.equals(link.provider()) || JobUrls.LEVER.equals(link.provider()))) {
			return Retrieval.paste("This job link did not include a posting id. Paste the job description.");
		}
		policy.requirePublic(link.retrievalUri());
		JobPageClient.FetchedPage page;
		try {
			page = pages.get(link.retrievalUri());
		}
		catch (InvalidFieldsException ex) {
			throw ex;
		}
		catch (JobFetchException ex) {
			return Retrieval.paste(ex.getMessage() + " Paste the job description.");
		}
		catch (RuntimeException ex) {
			return Retrieval.paste("The posting could not be retrieved. Paste the job description.");
		}
		if (page.status() == 401 || page.status() == 403 || page.status() == 429 || page.status() >= 500) {
			return Retrieval.paste("The site did not return the posting. Paste the job description.");
		}
		if (page.status() != 200) {
			return Retrieval.paste("The posting was not available. Paste the job description.");
		}
		if (restrictedHost(page.finalUri())) {
			return Retrieval.paste(restricted(providerOf(page.finalUri())));
		}
		String text = switch (link.provider()) {
			case JobUrls.GREENHOUSE -> greenhouse(page.body());
			case JobUrls.LEVER -> lever(page.body());
			default -> JsonLdJobs.text(page.body(), json);
		};
		if (text.isBlank()) {
			return Retrieval.paste("The page did not include a job description. Paste the job description.");
		}
		if (text.length() > 60_000) {
			return Retrieval.paste("The retrieved posting is too long. Paste the description you want saved.");
		}
		String method = switch (link.provider()) {
			case JobUrls.GREENHOUSE -> "greenhouse";
			case JobUrls.LEVER -> "lever";
			default -> "jsonld";
		};
		return Retrieval.fetched(text, method);
	}

	private String greenhouse(String body) {
		try {
			return GreenhouseJobs.text(json.readTree(body));
		}
		catch (RuntimeException ex) {
			return "";
		}
	}

	private String lever(String body) {
		try {
			return LeverJobs.text(json.readTree(body));
		}
		catch (RuntimeException ex) {
			return "";
		}
	}

	private static boolean restrictedHost(URI uri) {
		if (uri == null || uri.getHost() == null) {
			return false;
		}
		String provider = providerOf(uri);
		return JobUrls.LINKEDIN.equals(provider) || JobUrls.INDEED.equals(provider) || JobUrls.WORKDAY.equals(provider);
	}

	private static String providerOf(URI uri) {
		try {
			return JobUrls.parse(uri.toString()).provider();
		}
		catch (RuntimeException ex) {
			return "";
		}
	}

	private static String restricted(String provider) {
		String site = switch (provider) {
			case JobUrls.LINKEDIN -> "LinkedIn";
			case JobUrls.INDEED -> "Indeed";
			case JobUrls.WORKDAY -> "Workday";
			default -> "This site";
		};
		return site + " does not let Vettyou read this posting. Paste the job description.";
	}

	public record Retrieval(String body, String method, String message) {

		static Retrieval fetched(String body, String method) {
			return new Retrieval(body, method, "");
		}

		static Retrieval paste(String message) {
			return new Retrieval("", "", message);
		}

		boolean paste() {
			return body == null || body.isBlank();
		}

	}

}
