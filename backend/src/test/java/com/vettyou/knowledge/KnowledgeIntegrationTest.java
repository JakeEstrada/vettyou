package com.vettyou.knowledge;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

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

import com.vettyou.common.LineText;

import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "spring.profiles.active=test")
@AutoConfigureMockMvc
@Testcontainers
class KnowledgeIntegrationTest {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
			DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JsonMapper json;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void approvalIsRequiredAndAnotherAccountCannotSeeTheEntry() throws Exception {
		String email = "knowledge-" + UUID.randomUUID() + "@example.com";
		MockHttpSession owner = register(email);
		MockHttpSession other = register("other-" + UUID.randomUUID() + "@example.com");

		MvcResult created = mvc.perform(post("/api/v1/knowledge").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("accomplishment", "Built a JavaScript UI and a C++ firmware loop.")))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.status").value("candidate"))
			.andExpect(jsonPath("$.technologies").value("JavaScript, C++"))
			.andReturn();
		String id = json.readTree(created.getResponse().getContentAsString()).get("id").asString();

		mvc.perform(get("/api/v1/knowledge").session(other)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
		mvc.perform(put("/api/v1/knowledge/" + id).with(csrf()).session(other)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("accomplishment", "Built a JavaScript UI and a C++ firmware loop.")))
			.andExpect(status().isNotFound());

		mvc.perform(post("/api/v1/knowledge/" + id + "/decision").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"decision\":\"rejected\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("rejected"));

		mvc.perform(post("/api/v1/knowledge/" + id + "/decision").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"decision\":\"approved\"}"))
			.andExpect(status().isConflict());

		mvc.perform(put("/api/v1/knowledge/" + id).with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("accomplishment", "Built a Java service and a JavaScript UI.")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("candidate"))
			.andExpect(jsonPath("$.technologies").value("JavaScript, Java"));

		mvc.perform(post("/api/v1/knowledge").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"sourceType":"skill","employer":"","title":"Shop work","startDate":null,"endDate":null,"originalText":"I wrote JavaScript for the shop.","technologies":"Java"}
					"""))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.fieldErrors[0].field").value("technologies"));
	}

	@Test
	void deleteRemovesTheEmbeddingForThatLine() throws Exception {
		String email = "embed-" + UUID.randomUUID() + "@example.com";
		MockHttpSession owner = register(email);
		String text = "Built a Java service for the shop floor.";
		MvcResult created = mvc.perform(post("/api/v1/knowledge").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("accomplishment", text)))
			.andExpect(status().isCreated())
			.andReturn();
		String id = json.readTree(created.getResponse().getContentAsString()).get("id").asString();
		UUID userId = jdbc.queryForObject("select id from users where email = ?", UUID.class, email);
		String lineKey = LineText.sha256(LineText.normalize(text));
		jdbc.update("""
				INSERT INTO evidence_embeddings (id, user_id, line_key, kind, line_text, embedding)
				VALUES (?, ?, ?, 'knowledge', ?, (? || repeat('0,', 1535) || '0]')::vector)
				""", UUID.randomUUID(), userId, lineKey, LineText.normalize(text), "[");

		mvc.perform(delete("/api/v1/knowledge/" + id).with(csrf()).session(owner)).andExpect(status().isNoContent());

		Integer left = jdbc.queryForObject("select count(*) from evidence_embeddings where user_id = ? and line_key = ?",
				Integer.class, userId, lineKey);
		org.assertj.core.api.Assertions.assertThat(left).isZero();
	}

	private MockHttpSession register(String email) throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/auth/register").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"password\":\"password1\"}"))
			.andExpect(status().isCreated())
			.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

	private static String body(String type, String text) {
		return """
				{"sourceType":"%s","employer":"","title":"Shop work","startDate":null,"endDate":null,"originalText":"%s","technologies":""}
				""".formatted(type, text);
	}

}
