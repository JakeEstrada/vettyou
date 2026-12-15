package com.vettyou.auth;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/** Opens or clears the same server session a password login uses. */
@Component
public class AccountSession {

	private final UserDetailsService userDetails;

	private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

	public AccountSession(UserDetailsService userDetails) {
		this.userDetails = userDetails;
	}

	public void establish(String email, HttpServletRequest request, HttpServletResponse response) {
		UserDetails user = userDetails.loadUserByUsername(email);
		var authentication = UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(authentication);
		SecurityContextHolder.setContext(context);
		HttpSession existing = request.getSession(false);
		if (existing != null) {
			existing.invalidate();
		}
		securityContextRepository.saveContext(context, request, response);
	}

	public void logout(HttpServletRequest request, HttpServletResponse response) {
		new SecurityContextLogoutHandler().logout(request, response,
				SecurityContextHolder.getContext().getAuthentication());
	}

}
