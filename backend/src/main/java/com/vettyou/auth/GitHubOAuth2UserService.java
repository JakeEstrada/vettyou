package com.vettyou.auth;

import java.util.HashMap;
import java.util.Map;

import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;

/** GitHub is not OpenID Connect. A verified email is read once, then the access token is dropped. */
@Component
public class GitHubOAuth2UserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {

	private final DefaultOAuth2UserService delegate = new DefaultOAuth2UserService();

	private final GitHubVerifiedEmail emails;

	public GitHubOAuth2UserService(GitHubVerifiedEmail emails) {
		this.emails = emails;
	}

	@Override
	public OAuth2User loadUser(OAuth2UserRequest request) {
		OAuth2User user = delegate.loadUser(request);
		if (!"github".equals(request.getClientRegistration().getRegistrationId())) {
			return user;
		}
		String email = emails.primaryVerified(request.getAccessToken().getTokenValue());
		Map<String, Object> attributes = new HashMap<>(user.getAttributes());
		attributes.put("email", email);
		attributes.put("email_verified", email != null);
		return new DefaultOAuth2User(user.getAuthorities(), attributes, "id");
	}

}
