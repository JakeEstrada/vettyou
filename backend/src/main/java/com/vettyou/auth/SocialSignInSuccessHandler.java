package com.vettyou.auth;

import java.io.IOException;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Turns a provider login into the same session a password login uses, then sends the browser home. */
@Component
public class SocialSignInSuccessHandler implements AuthenticationSuccessHandler {

	private final SocialSignIn socialSignIn;

	private final AccountSession accountSession;

	private final FrontendOrigin origin;

	public SocialSignInSuccessHandler(SocialSignIn socialSignIn, AccountSession accountSession, FrontendOrigin origin) {
		this.socialSignIn = socialSignIn;
		this.accountSession = accountSession;
		this.origin = origin;
	}

	@Override
	public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
			Authentication authentication) throws IOException {
		try {
			VerifiedIdentity identity = read(authentication);
			UserAccount account = socialSignIn.signIn(identity.provider(), identity.subject(), identity.email(),
					identity.emailVerified());
			accountSession.establish(account.getEmail(), request, response);
			response.sendRedirect(origin.continueUrl());
		}
		catch (SocialEmailRequired ex) {
			accountSession.logout(request, response);
			response.sendRedirect(origin.loginError("email"));
		}
		catch (RuntimeException ex) {
			accountSession.logout(request, response);
			response.sendRedirect(origin.loginError("failed"));
		}
	}

	private static VerifiedIdentity read(Authentication authentication) {
		if (!(authentication instanceof OAuth2AuthenticationToken token)) {
			throw new SocialEmailRequired();
		}
		String provider = token.getAuthorizedClientRegistrationId();
		OAuth2User user = token.getPrincipal();
		if (user instanceof OidcUser oidc) {
			return new VerifiedIdentity(provider, oidc.getSubject(), oidc.getEmail(), verified(oidc));
		}
		Object id = user.getAttribute("id");
		Object email = user.getAttribute("email");
		Object verified = user.getAttribute("email_verified");
		boolean ok = Boolean.TRUE.equals(verified) || "true".equals(verified);
		return new VerifiedIdentity(provider, id == null ? "" : String.valueOf(id),
				email instanceof String text ? text : null, ok);
	}

	private static boolean verified(OidcUser oidc) {
		if (Boolean.TRUE.equals(oidc.getEmailVerified())) {
			return true;
		}
		Object claim = oidc.getClaim("email_verified");
		return Boolean.TRUE.equals(claim) || "true".equals(claim);
	}

	private record VerifiedIdentity(String provider, String subject, String email, boolean emailVerified) {
	}

}
