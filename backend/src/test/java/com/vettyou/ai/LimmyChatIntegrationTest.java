package com.vettyou.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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
		ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
		when(models.reply(anyString(), prompt.capture(), eq("limmy_reply"), anyString()))
			.thenAnswer(invocation -> "Heard. " + invocation.getArgument(1, String.class));
		MockHttpSession nurse = register("limmy-nurse-" + UUID.randomUUID() + "@example.com");
		MockHttpSession welder = register("limmy-welder-" + UUID.randomUUID() + "@example.com");
		saveJob(nurse, "City Hospital", "Nurse", "Worked a med-surg floor.");
		saveJob(welder, "Harbor Metal", "Welder", "Welded stainless pipe.");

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
			.content("{\"message\":\"What have I done?\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("Harbor Metal")))
			.andExpect(jsonPath("$.reply", org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("City Hospital"))))
			.andExpect(jsonPath("$.voice").value("hall"))
			.andExpect(jsonPath("$.audio").value("CQgH"));

		mvc.perform(post("/api/v1/limmy/chat").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"message\":\"What have I done?\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("City Hospital")))
			.andExpect(jsonPath("$.reply", org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Harbor Metal"))));

		assertThat(prompt.getAllValues().get(0)).contains("Harbor Metal").doesNotContain("City Hospital");
		assertThat(prompt.getAllValues().get(1)).contains("City Hospital").doesNotContain("Harbor Metal");
	}

	private void saveJob(MockHttpSession session, String employer, String title, String body) throws Exception {
		String json = "{\"employer\":\"" + employer + "\",\"title\":\"" + title
				+ "\",\"location\":\"\",\"current\":true,\"body\":\"" + body + "\"}";
		mvc.perform(post("/api/v1/experiences").with(csrf())
			.session(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json))
			.andExpect(status().isCreated());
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
