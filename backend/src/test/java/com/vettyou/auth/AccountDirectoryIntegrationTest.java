package com.vettyou.auth;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(properties = { "spring.profiles.active=test", "vettyou.ops.viewers=nurse-ops@example.com" })
@AutoConfigureMockMvc
@Testcontainers
class AccountDirectoryIntegrationTest {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
			DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void aViewerSeesEveryAccountIdAndAnotherAccountDoesNot() throws Exception {
		MockHttpSession nurse = register("nurse-ops@example.com");
		String welderEmail = "welder-dir-" + UUID.randomUUID() + "@example.com";
		MockHttpSession welder = register(welderEmail);
		mvc.perform(put("/api/v1/profile").with(csrf())
			.session(welder)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"displayName":"Harbor Welder","phone":"555-0142","location":"","website":"","linkedin":""}
					"""))
			.andExpect(status().isOk());
		UUID welderId = jdbc.queryForObject("select id from users where email = ?", UUID.class, welderEmail);
		jdbc.update(
				"insert into user_identities (id, user_id, provider, provider_subject, created_at) values (?, ?, 'github', ?, now())",
				UUID.randomUUID(), welderId, "gh-subject-secret");

		mvc.perform(get("/api/v1/ops/accounts")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/v1/ops/accounts").session(welder)).andExpect(status().isNotFound());

		MvcResult listed = mvc.perform(get("/api/v1/ops/accounts").session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.accounts[?(@.email == 'nurse-ops@example.com')].id").isNotEmpty())
			.andExpect(jsonPath("$.accounts[?(@.email == '" + welderEmail + "')].id").value(hasItem(welderId.toString())))
			.andExpect(jsonPath("$.accounts[?(@.email == '" + welderEmail + "')].displayName").value(hasItem("Harbor Welder")))
			.andExpect(jsonPath("$.accounts[?(@.email == '" + welderEmail + "')].hasPassword").value(hasItem(true)))
			.andExpect(jsonPath("$.accounts[?(@.email == '" + welderEmail + "')].providers[0]").value("github"))
			.andReturn();
		String body = listed.getResponse().getContentAsString();
		Assertions.assertThat(body).doesNotContain("555-0142").doesNotContain("passwordHash").doesNotContain("$2a$")
			.doesNotContain("gh-subject-secret");
	}

	private MockHttpSession register(String email) throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/auth/register").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"password\":\"password1\"}"))
			.andExpect(status().isCreated())
			.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

}
