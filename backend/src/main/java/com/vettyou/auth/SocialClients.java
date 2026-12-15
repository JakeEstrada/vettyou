package com.vettyou.auth;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.stereotype.Component;

/** Providers that have both a client id and a secret. The others stay hidden. */
@Component
public class SocialClients {

	private final List<ClientRegistration> registrations;

	public SocialClients(@Value("${vettyou.auth.frontend-origin:http://localhost:4200}") String origin,
			@Value("${vettyou.auth.google-client-id:}") String googleId,
			@Value("${vettyou.auth.google-client-secret:}") String googleSecret,
			@Value("${vettyou.auth.github-client-id:}") String githubId,
			@Value("${vettyou.auth.github-client-secret:}") String githubSecret,
			@Value("${vettyou.auth.linkedin-client-id:}") String linkedinId,
			@Value("${vettyou.auth.linkedin-client-secret:}") String linkedinSecret) {
		this.registrations = SocialRegistrations.build(origin, googleId, googleSecret, githubId, githubSecret,
				linkedinId, linkedinSecret);
	}

	public List<ClientRegistration> registrations() {
		return registrations;
	}

	public List<String> ids() {
		return registrations.stream().map(ClientRegistration::getRegistrationId).toList();
	}

	public boolean enabled(String provider) {
		return provider != null && ids().contains(provider);
	}

}
