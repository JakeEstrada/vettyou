package com.vettyou.auth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * One account per person. A known provider subject signs into that account. A new verified email joins the
 * password account with the same address, or opens an account when there is none.
 */
@Service
public class SocialSignIn {

	private final SocialAccountStore store;

	public SocialSignIn(SocialAccountStore store) {
		this.store = store;
	}

	public UserAccount signIn(String provider, String subject, String email, boolean emailVerified) {
		try {
			return store.link(provider, subject, email, emailVerified);
		}
		catch (DataIntegrityViolationException ex) {
			return store.find(provider, subject).orElseThrow(() -> ex);
		}
	}

}
