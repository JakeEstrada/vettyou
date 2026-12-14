package com.vettyou.evidence;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "spring.profiles.active=test")
@AutoConfigureMockMvc
@Testcontainers
class ReviewIsolationTest {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
			DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JsonMapper json;

	@Test
	void aNurseAndAWelderDoNotShareReviewLinesOrProjectSettings() throws Exception {
		MockHttpSession nurse = register("nurse-" + UUID.randomUUID() + "@example.com");
		MockHttpSession welder = register("welder-" + UUID.randomUUID() + "@example.com");

		MvcResult project = mvc.perform(post("/api/v1/projects/import").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"fileName":"unit.md","body":"# Unit notes\\n\\nA medical unit.\\n\\n## Features\\n- Taught a new nurse the medication routine before the shift"}
					"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.setting").value("professional"))
			.andReturn();
		String projectId = json.readTree(project.getResponse().getContentAsString()).get("id").asString();

		mvc.perform(put("/api/v1/projects/" + projectId).with(csrf())
			.session(welder)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"summary\":\"Taken\",\"repoUrl\":\"\",\"liveUrl\":\"\",\"setting\":\"personal\"}"))
			.andExpect(status().isNotFound());
		mvc.perform(put("/api/v1/projects/" + projectId).with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"summary\":\"A medical unit.\",\"repoUrl\":\"\",\"liveUrl\":\"\",\"setting\":\"secret\"}"))
			.andExpect(status().isUnprocessableContent());
		mvc.perform(put("/api/v1/projects/" + projectId).with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"summary\":\"A medical unit.\",\"repoUrl\":\"\",\"liveUrl\":\"\",\"setting\":\"academic\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.setting").value("academic"));

		mvc.perform(post("/api/v1/knowledge").with(csrf())
			.session(welder)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"sourceType":"accomplishment","employer":"City workshop","title":"Welder","originalText":"Fabricated structural steel for commercial buildings and checked each weld.","technologies":""}
					"""))
			.andExpect(status().isCreated());

		String resume = """
				Avery Chen

				Cared for assigned patients on a medical unit and recorded each medication given.
				""";
		mvc.perform(post("/api/v1/resumes/import").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(java.util.Map.of("fileName", "nurse.txt", "body", resume, "encoding", "text"))))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.reviewLines.length()").value(1))
			.andExpect(jsonPath("$.reviewLines[0].label").value(
					"Cared for assigned patients on a medical unit and recorded each medication given."));

		mvc.perform(post("/api/v1/resumes/import").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(java.util.Map.of("fileName", "nurse.txt", "body", resume, "encoding", "text"))))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.reviewLines.length()").value(0));

		mvc.perform(get("/api/v1/review").session(nurse))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("Taught a new nurse the medication routine before the shift")))
			.andExpect(content().string(containsString("assigned patients")))
			.andExpect(content().string(not(containsString("structural steel"))));
		mvc.perform(get("/api/v1/review").session(welder))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].text").value(
					"Fabricated structural steel for commercial buildings and checked each weld."));
		mvc.perform(get("/api/v1/knowledge").session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.originalText == 'Fabricated structural steel for commercial buildings and checked each weld.')]").doesNotExist());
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
