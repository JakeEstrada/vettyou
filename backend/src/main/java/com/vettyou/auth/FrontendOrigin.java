package com.vettyou.auth;

import java.net.URI;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The site the browser is on. Provider callbacks and the page after sign-in stay on this origin. */
@Component
public class FrontendOrigin {

	static final String FALLBACK = "http://localhost:4200";

	private static final Set<String> ERRORS = Set.of("email", "denied", "unavailable", "failed");

	private final String origin;

	public FrontendOrigin(@Value("${vettyou.auth.frontend-origin:http://localhost:4200}") String raw) {
		this.origin = normalize(raw);
	}

	public String origin() {
		return origin;
	}

	public String callback(String provider) {
		return origin + "/api/v1/auth/oauth/callback/" + provider;
	}

	public String continueUrl() {
		return origin + "/auth/continue";
	}

	public String loginError(String code) {
		String safe = ERRORS.contains(code) ? code : "failed";
		return origin + "/login?error=" + safe;
	}

	static String normalize(String raw) {
		String trimmed = raw == null ? "" : raw.trim();
		while (trimmed.endsWith("/")) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		try {
			URI uri = URI.create(trimmed);
			String scheme = uri.getScheme();
			boolean http = "http".equals(scheme) || "https".equals(scheme);
			boolean bare = uri.getHost() != null && uri.getUserInfo() == null && uri.getQuery() == null
					&& uri.getFragment() == null && (uri.getPath() == null || uri.getPath().isEmpty());
			if (http && bare) {
				return trimmed;
			}
		}
		catch (IllegalArgumentException ex) {
			return FALLBACK;
		}
		return FALLBACK;
	}

}
