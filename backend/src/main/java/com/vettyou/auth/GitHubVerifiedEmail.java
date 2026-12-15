package com.vettyou.auth;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.stereotype.Component;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** GitHub's profile often hides the email. The verified primary address comes from the emails API. */
@Component
public class GitHubVerifiedEmail {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final HttpClient http = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NEVER)
		.connectTimeout(Duration.ofSeconds(5))
		.build();

	public String primaryVerified(String accessToken) {
		if (accessToken == null || accessToken.isBlank()) {
			return null;
		}
		HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.github.com/user/emails"))
			.header("Authorization", "Bearer " + accessToken)
			.header("Accept", "application/vnd.github+json")
			.header("User-Agent", "vettyou")
			.timeout(Duration.ofSeconds(10))
			.GET()
			.build();
		try {
			var response = http.send(request, BodyHandlers.ofInputStream());
			try (InputStream body = response.body()) {
				byte[] bytes = body.readNBytes(65_537);
				if (response.statusCode() != 200 || bytes.length > 65_536) {
					return null;
				}
				return choose(new String(bytes, StandardCharsets.UTF_8));
			}
		}
		catch (IOException ex) {
			return null;
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			return null;
		}
	}

	static String choose(String body) {
		JsonNode node;
		try {
			node = JSON.readTree(body);
		}
		catch (JacksonException ex) {
			return null;
		}
		if (node == null || !node.isArray()) {
			return null;
		}
		String fallback = null;
		for (JsonNode item : node) {
			JsonNode verified = item.path("verified");
			if (!verified.isBoolean() || !verified.asBoolean()) {
				continue;
			}
			String email = item.path("email").asString("").trim();
			if (email.isBlank() || email.indexOf('@') < 1 || email.contains(" ")) {
				continue;
			}
			JsonNode primary = item.path("primary");
			if (primary.isBoolean() && primary.asBoolean()) {
				return email;
			}
			if (fallback == null) {
				fallback = email;
			}
		}
		return fallback;
	}

}
