package com.vettyou.auth;

import java.util.ArrayList;
import java.util.List;

import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.IdTokenClaimNames;

/**
 * Builds the three provider registrations from configured keys. A blank id or secret leaves that provider off.
 * Redirects use the site origin, not whatever host the API process sees behind a proxy.
 */
final class SocialRegistrations {

	private SocialRegistrations() {
	}

	static List<ClientRegistration> build(String origin, String googleId, String googleSecret, String githubId,
			String githubSecret, String linkedinId, String linkedinSecret) {
		String base = FrontendOrigin.normalize(origin);
		List<ClientRegistration> list = new ArrayList<>();
		if (present(googleId, googleSecret)) {
			list.add(google(base, googleId.trim(), googleSecret.trim()));
		}
		if (present(githubId, githubSecret)) {
			list.add(ClientRegistration.withRegistrationId("github")
				.clientId(githubId.trim())
				.clientSecret(githubSecret.trim())
				.clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
				.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
				.redirectUri(base + "/api/v1/auth/oauth/callback/github")
				.scope("read:user", "user:email")
				.authorizationUri("https://github.com/login/oauth/authorize")
				.tokenUri("https://github.com/login/oauth/access_token")
				.userInfoUri("https://api.github.com/user")
				.userNameAttributeName("id")
				.clientName("GitHub")
				.build());
		}
		if (present(linkedinId, linkedinSecret)) {
			list.add(ClientRegistration.withRegistrationId("linkedin")
				.clientId(linkedinId.trim())
				.clientSecret(linkedinSecret.trim())
				.clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
				.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
				.redirectUri(base + "/api/v1/auth/oauth/callback/linkedin")
				.scope("openid", "profile", "email")
				.authorizationUri("https://www.linkedin.com/oauth/v2/authorization")
				.tokenUri("https://www.linkedin.com/oauth/v2/accessToken")
				.userInfoUri("https://api.linkedin.com/v2/userinfo")
				.jwkSetUri("https://www.linkedin.com/oauth/openid/jwks")
				.issuerUri("https://www.linkedin.com/oauth")
				.userNameAttributeName("sub")
				.clientName("LinkedIn")
				.build());
		}
		return List.copyOf(list);
	}

	private static ClientRegistration google(String origin, String clientId, String clientSecret) {
		return ClientRegistration.withRegistrationId("google")
			.clientId(clientId)
			.clientSecret(clientSecret)
			.clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
			.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
			.redirectUri(origin + "/api/v1/auth/oauth/callback/google")
			.scope("openid", "profile", "email")
			.authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
			.tokenUri("https://www.googleapis.com/oauth2/v4/token")
			.jwkSetUri("https://www.googleapis.com/oauth2/v3/certs")
			.issuerUri("https://accounts.google.com")
			.userInfoUri("https://www.googleapis.com/oauth2/v3/userinfo")
			.userNameAttributeName(IdTokenClaimNames.SUB)
			.clientName("Google")
			.build();
	}

	private static boolean present(String id, String secret) {
		return id != null && !id.isBlank() && secret != null && !secret.isBlank();
	}

}
