package com.vettyou.auth;

import java.io.IOException;

import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class SocialSignInFailureHandler implements AuthenticationFailureHandler {

	private final AccountSession accountSession;

	private final FrontendOrigin origin;

	public SocialSignInFailureHandler(AccountSession accountSession, FrontendOrigin origin) {
		this.accountSession = accountSession;
		this.origin = origin;
	}

	@Override
	public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException exception) throws IOException {
		String code = "failed";
		if (exception instanceof OAuth2AuthenticationException oauth) {
			String error = oauth.getError().getErrorCode();
			if ("access_denied".equals(error)) {
				code = "denied";
			}
			else if ("client_registration_not_found".equals(error)) {
				code = "unavailable";
			}
		}
		accountSession.logout(request, response);
		response.sendRedirect(origin.loginError(code));
	}

}
