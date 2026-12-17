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

/**
 * Advice eval: Limmy's prompt gets curated guidance for a coaching question, and each account still only sees its own
 * Career Library.
 */
@SpringBootTest(properties = { "spring.profiles.active=test", "vettyou.speech.api-key=", "vettyou.speech.voice-id=" })
@AutoConfigureMockMvc
@Testcontainers
class LimmyGuidanceEvalIntegrationTest {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
			DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private GuidanceLibrary guidance;

	@MockitoBean
	private OpenAiClient models;

	@MockitoBean
	private ElevenLabsSpeech speech;

	@Test
	void adviceQuestionLoadsGuidanceAndKeepsAccountsIsolated() throws Exception {
		when(speech.enabled()).thenReturn(false);
		when(models.embeddingsEnabled()).thenReturn(false);
		guidance.ensureSeeded();
		ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
		when(models.reply(anyString(), prompt.capture(), eq("limmy_reply"), anyString()))
			.thenAnswer(invocation -> "Keep bullets short and clear.");

		MockHttpSession nurse = register("guidance-nurse-" + UUID.randomUUID() + "@example.com");
		MockHttpSession welder = register("guidance-welder-" + UUID.randomUUID() + "@example.com");
		saveJob(nurse, "City Hospital", "Nurse", "Worked a med-surg floor.");
		saveJob(welder, "Harbor Metal", "Welder", "Welded stainless pipe.");

		mvc.perform(post("/api/v1/limmy/chat").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"message\":\"How should I write strong resume bullets?\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.reply").value("Keep bullets short and clear."));

		mvc.perform(post("/api/v1/limmy/chat").with(csrf())
			.session(welder)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"message\":\"How should I write strong resume bullets?\"}"))
			.andExpect(status().isOk());

		assertThat(prompt.getAllValues()).hasSize(2);
		assertThat(prompt.getAllValues().get(0)).contains("Published guidance").contains("City Hospital")
			.doesNotContain("Harbor Metal");
		assertThat(prompt.getAllValues().get(1)).contains("Published guidance").contains("Harbor Metal")
			.doesNotContain("City Hospital");
		assertThat(prompt.getAllValues().get(0)).containsAnyOf("resume", "Résumé", "recruiter", "hiring", "bullet",
				"interview");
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
