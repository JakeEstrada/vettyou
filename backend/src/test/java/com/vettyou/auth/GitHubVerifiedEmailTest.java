package com.vettyou.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class GitHubVerifiedEmailTest {

	@Test
	void primaryVerifiedEmailWinsOverAnotherVerifiedAddress() {
		String body = """
				[
				  {"email":"old@example.com","primary":false,"verified":true},
				  {"email":"main@example.com","primary":true,"verified":true},
				  {"email":"nope@example.com","primary":true,"verified":false}
				]
				""";

		assertEquals("main@example.com", GitHubVerifiedEmail.choose(body));
	}

	@Test
	void anUnverifiedAddressIsIgnored() {
		assertNull(GitHubVerifiedEmail.choose("""
				[{"email":"nope@example.com","primary":true,"verified":false}]
				"""));
		assertNull(GitHubVerifiedEmail.choose("not-json"));
		assertNull(GitHubVerifiedEmail.choose("{\"email\":\"a@example.com\"}"));
	}

	@Test
	void aVerifiedBackupIsUsedWhenNothingIsPrimary() {
		assertEquals("backup@example.com", GitHubVerifiedEmail.choose("""
				[{"email":"backup@example.com","primary":false,"verified":true}]
				"""));
	}

}
