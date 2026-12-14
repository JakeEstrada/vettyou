package com.vettyou.jobs;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.vettyou.common.InvalidFieldsException;

/** Normalizes a job URL and names the provider. Does not open a connection. */
final class JobUrls {

	static final String GREENHOUSE = "greenhouse";

	static final String LEVER = "lever";

	static final String LINKEDIN = "linkedin";

	static final String INDEED = "indeed";

	static final String WORKDAY = "workday";

	static final String EMPLOYER = "employer";

	private static final Pattern GREENHOUSE_JOB = Pattern.compile("^/([^/]+)/jobs/(\\d+)/?$");

	private static final Pattern LEVER_JOB = Pattern.compile("^/([^/]+)/([0-9a-fA-F-]{36})/?$");

	private static final Pattern LEVER_API = Pattern.compile("^/v0/postings/([^/]+)/([0-9a-fA-F-]{36})/?$");

	private static final Set<String> TRACKING = Set.of("utm_source", "utm_medium", "utm_campaign", "utm_term",
			"utm_content", "utm_id", "gclid", "fbclid", "mc_cid", "mc_eid", "gh_src", "lever-source", "lever-origin",
			"trk", "trackingid", "_hsenc", "_hsmi", "source", "ref");

	private JobUrls() {
	}

	static JobLink parse(String raw) {
		if (raw == null || raw.isBlank()) {
			throw new InvalidFieldsException("url", "Enter the job posting URL.");
		}
		String trimmed = raw.strip();
		if (trimmed.length() > 2000) {
			throw new InvalidFieldsException("url", "That URL is too long.");
		}
		URI uri;
		try {
			uri = URI.create(trimmed);
		}
		catch (IllegalArgumentException ex) {
			throw new InvalidFieldsException("url", "Enter an https job posting URL.");
		}
		if (uri.getRawUserInfo() != null) {
			throw new InvalidFieldsException("url", "Enter an https job posting URL.");
		}
		if (!"https".equalsIgnoreCase(uri.getScheme())) {
			throw new InvalidFieldsException("url", "Use an https address.");
		}
		if (uri.getPort() != -1 && uri.getPort() != 443) {
			throw new InvalidFieldsException("url", "Use an https address.");
		}
		String host = uri.getHost();
		if (host == null || host.isBlank()) {
			throw new InvalidFieldsException("url", "Enter an https job posting URL.");
		}
		host = host.toLowerCase(Locale.ROOT);
		if (JobUrlPolicy.blockedName(host) || JobUrlPolicy.privateLiteral(host)) {
			throw new InvalidFieldsException("url", "That address cannot be retrieved.");
		}
		String path = uri.getPath() == null ? "" : uri.getPath();
		String query = keptQuery(uri.getRawQuery());
		String canonical = "https://" + host + (path.isEmpty() ? "/" : stripTrailing(path))
				+ (query.isEmpty() ? "" : "?" + query);
		String provider = provider(host, path);
		String externalId = externalId(provider, host, path, uri.getRawQuery());
		URI retrieval = retrieval(provider, host, path, uri.getRawQuery(), canonical);
		boolean restricted = LINKEDIN.equals(provider) || INDEED.equals(provider) || WORKDAY.equals(provider);
		return new JobLink(URI.create(canonical), canonical, provider, externalId, retrieval, restricted);
	}

	private static String provider(String host, String path) {
		if (host.equals("boards.greenhouse.io") || host.equals("job-boards.greenhouse.io")
				|| host.equals("boards-api.greenhouse.io")) {
			return GREENHOUSE;
		}
		if (host.equals("jobs.lever.co") || host.equals("api.lever.co")) {
			return LEVER;
		}
		if (host.equals("linkedin.com") || host.endsWith(".linkedin.com") || host.equals("lnkd.in")) {
			return LINKEDIN;
		}
		if (host.equals("indeed.com") || host.endsWith(".indeed.com")) {
			return INDEED;
		}
		if (host.endsWith("myworkdayjobs.com") || host.endsWith("myworkday.com") || host.endsWith("myworkdaysite.com")) {
			return WORKDAY;
		}
		return EMPLOYER;
	}

	private static String externalId(String provider, String host, String path, String rawQuery) {
		if (GREENHOUSE.equals(provider)) {
			if (host.equals("boards-api.greenhouse.io")) {
				Matcher api = Pattern.compile("^/v1/boards/([^/]+)/jobs/(\\d+)/?$").matcher(path);
				if (api.matches()) {
					return api.group(1) + ":" + api.group(2);
				}
			}
			Matcher job = GREENHOUSE_JOB.matcher(path);
			if (job.matches()) {
				return job.group(1) + ":" + job.group(2);
			}
			String board = queryValue(rawQuery, "for");
			String token = queryValue(rawQuery, "token");
			if (!board.isEmpty() && token.chars().allMatch(Character::isDigit)) {
				return board + ":" + token;
			}
		}
		if (LEVER.equals(provider)) {
			Matcher site = host.equals("api.lever.co") ? LEVER_API.matcher(path) : LEVER_JOB.matcher(path);
			if (site.matches()) {
				return site.group(1) + ":" + site.group(2).toLowerCase(Locale.ROOT);
			}
		}
		return "";
	}

	private static URI retrieval(String provider, String host, String path, String rawQuery, String canonical) {
		if (GREENHOUSE.equals(provider) && !externalId(provider, host, path, rawQuery).isEmpty()) {
			String[] parts = externalId(provider, host, path, rawQuery).split(":", 2);
			return URI.create("https://boards-api.greenhouse.io/v1/boards/" + parts[0] + "/jobs/" + parts[1]
					+ "?content=true");
		}
		if (LEVER.equals(provider) && !externalId(provider, host, path, rawQuery).isEmpty()) {
			String[] parts = externalId(provider, host, path, rawQuery).split(":", 2);
			return URI.create("https://api.lever.co/v0/postings/" + parts[0] + "/" + parts[1]);
		}
		return URI.create(canonical);
	}

	private static String keptQuery(String raw) {
		if (raw == null || raw.isBlank()) {
			return "";
		}
		TreeMap<String, List<String>> kept = new TreeMap<>();
		for (String pair : raw.split("&")) {
			if (pair.isEmpty()) {
				continue;
			}
			int cut = pair.indexOf('=');
			String name = cut < 0 ? pair : pair.substring(0, cut);
			String value = cut < 0 ? "" : pair.substring(cut + 1);
			String key = name.toLowerCase(Locale.ROOT);
			if (key.startsWith("utm_") || TRACKING.contains(key)) {
				continue;
			}
			kept.computeIfAbsent(name, ignored -> new ArrayList<>()).add(value);
		}
		StringBuilder query = new StringBuilder();
		kept.forEach((name, values) -> {
			for (String value : values) {
				if (!query.isEmpty()) {
					query.append('&');
				}
				query.append(name);
				if (!value.isEmpty()) {
					query.append('=').append(value);
				}
			}
		});
		return query.toString();
	}

	private static String queryValue(String raw, String name) {
		if (raw == null) {
			return "";
		}
		for (String pair : raw.split("&")) {
			int cut = pair.indexOf('=');
			String key = cut < 0 ? pair : pair.substring(0, cut);
			if (key.equals(name)) {
				return cut < 0 ? "" : pair.substring(cut + 1);
			}
		}
		return "";
	}

	private static String stripTrailing(String path) {
		if (path.length() > 1 && path.endsWith("/")) {
			return path.substring(0, path.length() - 1);
		}
		return path;
	}

}
