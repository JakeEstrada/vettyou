package com.vettyou.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;

class SocialRegistrationsTest {

	@Test
	void blankKeysAreLeftOutAndTheCallbackStaysOnTheSite() {
		List<ClientRegistration> list = SocialRegistrations.build("https://www.vettyou.com/", "google-id", "google-secret",
				" ", "github-secret", "linkedin-id", "linkedin-secret");

		assertEquals(List.of("google", "linkedin"), list.stream().map(ClientRegistration::getRegistrationId).toList());
		assertEquals("https://www.vettyou.com/api/v1/auth/oauth/callback/google", list.get(0).getRedirectUri());
		assertTrue(list.get(0).getScopes().contains("email"));
		assertEquals(ClientAuthenticationMethod.CLIENT_SECRET_POST, list.get(1).getClientAuthenticationMethod());
		assertEquals("https://www.vettyou.com/api/v1/auth/oauth/callback/linkedin", list.get(1).getRedirectUri());
	}

	@Test
	void githubAsksForTheVerifiedEmailAndABadOriginFallsBack() {
		ClientRegistration github = SocialRegistrations
			.build("javascript:alert(1)", "", "", "github-id", "github-secret", "", "")
			.get(0);

		assertEquals("github", github.getRegistrationId());
		assertTrue(github.getScopes().contains("user:email"));
		assertEquals("http://localhost:4200/api/v1/auth/oauth/callback/github", github.getRedirectUri());
		assertEquals("http://localhost:4200/api/v1/auth/oauth/callback/google",
				SocialRegistrations.build("http://localhost:4200/app", "id", "secret", "", "", "", "").get(0).getRedirectUri());
	}

}
