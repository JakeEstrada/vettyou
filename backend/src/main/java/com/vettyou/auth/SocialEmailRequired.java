package com.vettyou.auth;

/** The provider did not share a verified email, so no account is created or joined. */
public class SocialEmailRequired extends RuntimeException {

	public SocialEmailRequired() {
		super("A verified email is required");
	}

}
