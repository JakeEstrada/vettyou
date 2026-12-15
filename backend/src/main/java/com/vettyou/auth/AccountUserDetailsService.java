package com.vettyou.auth;

import java.util.UUID;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AccountUserDetailsService implements UserDetailsService {

	/** A provider-only account has no password. This hash matches a value that is never stored. */
	private static final String NO_PASSWORD = new BCryptPasswordEncoder().encode(UUID.randomUUID().toString());

	private final UserRepository users;

	public AccountUserDetailsService(UserRepository users) {
		this.users = users;
	}

	@Override
	public UserDetails loadUserByUsername(String email) {
		UserAccount account = users.findByEmail(AuthService.normalize(email))
			.orElseThrow(() -> new UsernameNotFoundException("Unknown email"));
		String password = account.getPasswordHash() == null ? NO_PASSWORD : account.getPasswordHash();
		return User.withUsername(account.getEmail()).password(password).roles("USER").build();
	}

}
