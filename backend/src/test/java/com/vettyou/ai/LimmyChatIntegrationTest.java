package com.vettyou.ai;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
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

@SpringBootTest(properties = { "spring.profiles.active=test", "vettyou.speech.api-key=", "vettyou.speech.voice-id=" })
@AutoConfigureMockMvc
@Testcontainers
class LimmyChatIntegrationTest {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
			DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private OpenAiClient models;

	@MockitoBean
	private ElevenLabsSpeech speech;

	@Test
	void eachAccountHearsOnlyItsOwnTurnAndAVisitorCannotTalk() throws Exception {
		when(speech.enabled()).thenReturn(true);
		when(speech.mpeg(anyString())).thenReturn(new byte[] { 9, 8, 7 });
		when(models.reply(anyString(), anyString(), eq("limmy_reply"), anyString()))
			.thenAnswer(invocation -> "Heard. " + invocation.getArgument(1, String.class));
		MockHttpSession nurse = register("limmy-nurse-" + UUID.randomUUID() + "@example.com");
		MockHttpSession welder = register("limmy-welder-" + UUID.randomUUID() + "@example.com");

		mvc.perform(post("/api/v1/limmy/chat").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"message\":\"I work nights on a med-surg floor.\"}"))
			.andExpect(status().isUnauthorized());

		mvc.perform(post("/api/v1/limmy/chat").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"message\":\"\"}"))
			.andExpect(status().isUnprocessableContent());

		mvc.perform(post("/api/v1/limmy/chat").with(csrf())
			.session(welder)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"message\":\"I weld stainless pipe.\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("stainless pipe")))
			.andExpect(jsonPath("$.reply", org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("med-surg"))))
			.andExpect(jsonPath("$.voice").value("hall"))
			.andExpect(jsonPath("$.audio").value("CQgH"));

		mvc.perform(post("/api/v1/limmy/chat").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"message\":\"I work nights on a med-surg floor.\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("med-surg")))
			.andExpect(jsonPath("$.reply", org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("stainless"))));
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
