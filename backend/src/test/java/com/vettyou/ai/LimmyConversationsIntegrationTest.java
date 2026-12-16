package com.vettyou.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest(properties = { "spring.profiles.active=test", "vettyou.speech.api-key=", "vettyou.speech.voice-id=" })
@AutoConfigureMockMvc
@Testcontainers
class LimmyConversationsIntegrationTest {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
			DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	private final ObjectMapper json = new ObjectMapper();

	@MockitoBean
	private OpenAiClient models;

	@MockitoBean
	private ElevenLabsSpeech speech;

	@Test
	void oneAccountCannotReadOrWriteAnotherAccountsLimmyFolder() throws Exception {
		when(speech.enabled()).thenReturn(false);
		when(models.reply(anyString(), anyString(), eq("limmy_reply"), anyString())).thenReturn("Saved for you.");
		MockHttpSession nurse = register("limmy-save-nurse-" + UUID.randomUUID() + "@example.com");
		MockHttpSession welder = register("limmy-save-welder-" + UUID.randomUUID() + "@example.com");

		MvcResult projectResult = mvc.perform(post("/api/v1/limmy/projects").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Night shift search\"}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.name").value("Night shift search"))
			.andReturn();
		UUID projectId = UUID.fromString(json.readTree(projectResult.getResponse().getContentAsString()).get("id").asText());

		MvcResult threadResult = mvc.perform(post("/api/v1/limmy/threads").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"projectId\":\"" + projectId + "\",\"title\":\"New chat\"}"))
			.andExpect(status().isCreated())
			.andReturn();
		UUID threadId = UUID.fromString(json.readTree(threadResult.getResponse().getContentAsString()).get("id").asText());

		mvc.perform(post("/api/v1/limmy/chat").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"message\":\"Tell me about my career library\",\"threadId\":\"" + threadId + "\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.reply").value("Saved for you."))
			.andExpect(jsonPath("$.threadId").value(threadId.toString()));

		mvc.perform(get("/api/v1/limmy/threads/" + threadId).session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.messages.length()").value(2))
			.andExpect(jsonPath("$.messages[0].from").value("you"))
			.andExpect(jsonPath("$.messages[0].text").value("Tell me about my career library"))
			.andExpect(jsonPath("$.messages[1].from").value("limmy"))
			.andExpect(jsonPath("$.title").value("Tell me about my career library"));

		mvc.perform(get("/api/v1/limmy/projects").session(welder))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));
		mvc.perform(get("/api/v1/limmy/threads").session(welder))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));
		mvc.perform(get("/api/v1/limmy/threads/" + threadId).session(welder)).andExpect(status().isNotFound());
		mvc.perform(post("/api/v1/limmy/chat").with(csrf())
			.session(welder)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"message\":\"Peek\",\"threadId\":\"" + threadId + "\"}"))
			.andExpect(status().isNotFound());
		mvc.perform(delete("/api/v1/limmy/threads/" + threadId).with(csrf()).session(welder))
			.andExpect(status().isNotFound());

		mvc.perform(get("/api/v1/limmy/threads").session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].id").value(threadId.toString()));

		JsonNode nurseProjects = json.readTree(mvc.perform(get("/api/v1/limmy/projects").session(nurse))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString());
		assertThat(nurseProjects).hasSize(1);
		assertThat(nurseProjects.get(0).get("id").asText()).isEqualTo(projectId.toString());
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
