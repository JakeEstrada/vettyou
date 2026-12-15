package com.vettyou.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(properties = {
	"spring.profiles.active=test",
	"vettyou.auth.frontend-origin=http://localhost:4200",
	"vettyou.auth.google-client-id=",
	"vettyou.auth.google-client-secret=",
	"vettyou.auth.github-client-id=",
	"vettyou.auth.github-client-secret=",
	"vettyou.auth.linkedin-client-id=",
	"vettyou.auth.linkedin-client-secret="
})
@AutoConfigureMockMvc
@Testcontainers
class AuthIntegrationTest {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private SocialSignIn social;

	@Autowired
	private AccountSession sessions;

	@Autowired
	private UserRepository users;

	@Test
	void registerLoginAndMeStayWithTheSignedInUser() throws Exception {
		String first = "first-" + UUID.randomUUID() + "@example.com";
		String second = "second-" + UUID.randomUUID() + "@example.com";

		MockHttpSession firstSession = register(first, "password1");
		mvc.perform(get("/api/v1/me").session(firstSession))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(first));

		MockHttpSession secondSession = register(second, "password2");
		mvc.perform(get("/api/v1/me").session(secondSession))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(second));
		mvc.perform(get("/api/v1/me").session(firstSession))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(first));

		mvc.perform(post("/api/v1/auth/register").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body(first, "password1")))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));

		mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());

		mvc.perform(post("/api/v1/auth/login").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body(first, "wrong-password")))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

		MvcResult login = mvc.perform(post("/api/v1/auth/login").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body(first.toUpperCase(), "password1")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(first))
			.andReturn();
		mvc.perform(post("/api/v1/auth/logout").with(csrf()).session((MockHttpSession) login.getRequest().getSession()))
			.andExpect(status().isNoContent());
	}

	@Test
	void providerSignInStaysOnThatAccountAndDoesNotOpenOneWithoutAVerifiedEmail() throws Exception {
		mvc.perform(get("/api/v1/auth/providers"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.providers").isEmpty());
		mvc.perform(get("/api/v1/auth/social/google"))
			.andExpect(status().isFound())
			.andExpect(redirectedUrl("http://localhost:4200/login?error=unavailable"));

		String nurseEmail = "nurse-" + UUID.randomUUID() + "@example.com";
		String nurseSubject = "google-nurse-" + UUID.randomUUID();
		UserAccount nurse = social.signIn("google", nurseSubject, nurseEmail, true);
		assertNull(nurse.getPasswordHash());
		assertEquals(nurse.getId(), social.signIn("Google", " " + nurseSubject + " ", "other-" + nurseEmail, true).getId());
		assertEquals(nurseEmail, users.findById(nurse.getId()).orElseThrow().getEmail());

		String welderEmail = "welder-" + UUID.randomUUID() + "@example.com";
		String welderSubject = "github-welder-" + UUID.randomUUID();
		UserAccount welder = social.signIn("github", welderSubject, welderEmail, true);
		assertNotEquals(nurse.getId(), welder.getId());
		assertEquals(welder.getId(), social.signIn("linkedin", "li-" + UUID.randomUUID(), welderEmail.toUpperCase(), true).getId());

		String painterEmail = "painter-" + UUID.randomUUID() + "@example.com";
		assertThrows(SocialEmailRequired.class, () -> social.signIn("google", "sub-" + UUID.randomUUID(), painterEmail, false));
		assertTrue(users.findByEmail(painterEmail).isEmpty());
		assertThrows(IllegalArgumentException.class, () -> social.signIn("facebook", "sub", "a@example.com", true));

		mvc.perform(post("/api/v1/auth/login").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body(nurseEmail, "password1")))
			.andExpect(status().isUnauthorized());

		MockHttpSession nurseSession = sessionFor(nurseEmail);
		MockHttpSession welderSession = sessionFor(welderEmail);
		mvc.perform(get("/api/v1/me").session(nurseSession))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(nurseEmail));
		mvc.perform(get("/api/v1/me").session(welderSession))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(welderEmail));
		mvc.perform(get("/api/v1/me").session(nurseSession))
			.andExpect(jsonPath("$.email").value(nurseEmail));
	}

	@Test
	void aVerifiedProviderEmailJoinsThePasswordAccount() throws Exception {
		String email = "both-" + UUID.randomUUID() + "@example.com";
		register(email, "password1");
		UserAccount linked = social.signIn("google", "google-" + UUID.randomUUID(), email.toUpperCase(), true);
		assertEquals(email, linked.getEmail());
		assertNotNull(linked.getPasswordHash());

		mvc.perform(post("/api/v1/auth/login").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body(email, "password1")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(email));
		mvc.perform(get("/api/v1/me").session(sessionFor(email)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(email));
	}

	private MockHttpSession sessionFor(String email) {
		MockHttpServletRequest request = new MockHttpServletRequest();
		sessions.establish(email, request, new MockHttpServletResponse());
		return (MockHttpSession) request.getSession(false);
	}

	private MockHttpSession register(String email, String password) throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/auth/register").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body(email, password)))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.email").value(email))
			.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

	private static String body(String email, String password) {
		return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
	}

}
