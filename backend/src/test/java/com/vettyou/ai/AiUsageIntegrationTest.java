package com.vettyou.ai;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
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
class AiUsageIntegrationTest {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
			DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private AiRunRecorder recorder;

	@Test
	void operatorsSeeCountsWithoutPromptTextAndOtherAccountsDoNot() throws Exception {
		MockHttpSession nurse = register("nurse-ops@example.com");
		MockHttpSession welder = register("welder-ops-" + UUID.randomUUID() + "@example.com");
		UUID welderId = jdbc.queryForObject("select id from users where email like 'welder-ops-%'", UUID.class);
		MvcResult posted = mvc.perform(post("/api/v1/jobs").with(csrf())
			.session(welder)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"body\":\"Pipe Welder at Harbor Fabrication\\nRequired: TIG welding on stainless pipe\"}"))
			.andExpect(status().isAccepted())
			.andReturn();
		String postingId = com.jayway.jsonpath.JsonPath.read(posted.getResponse().getContentAsString(), "$.id");
		try (AiActor.Pinned read = AiActor.pin(welderId, UUID.fromString(postingId), null, "posting_read")) {
			recorder.record(new AiObservation("gpt-5-mini", "job_posting", "chat", "ok", 1000, 100, 40, 1, 1, ""));
		}
		try (AiActor.Pinned match = AiActor.pin(welderId, UUID.fromString(postingId), null, "evidence_match")) {
			recorder.record(new AiObservation("text-embedding-3-small", "evidence_embedding", "embedding", "ok", 500,
					null, 10, 0, 0, ""));
		}
		AiActor.set(welderId);
		try {
			recorder.record(new AiObservation("gpt-5-mini", "job_posting", "chat", "ok", 1000, 100, 40, 1, 0, ""));
		}
		finally {
			AiActor.clear();
		}
		mvc.perform(get("/api/v1/jobs/" + postingId + "/package").session(welder))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.aiUsage.calls").value(2))
			.andExpect(jsonPath("$.aiUsage.promptTokens").value(1500))
			.andExpect(jsonPath("$.aiUsage.retries").value(1))
			.andExpect(jsonPath("$.aiUsage.validationFailures").value(1))
			.andExpect(jsonPath("$.aiUsage.embeddingCostMicros").isNumber())
			.andExpect(jsonPath("$.aiUsage.retryCostMicros").isNumber())
			.andExpect(jsonPath("$.aiUsage.stages[0].stage").value("posting_read"))
			.andExpect(jsonPath("$.aiUsage.stages[1].stage").value("evidence_match"));
		mvc.perform(get("/api/v1/jobs/" + postingId + "/package").session(nurse)).andExpect(status().isNotFound());
		Integer textColumns = jdbc.queryForObject("""
				select count(*) from information_schema.columns
				where table_name = 'ai_runs'
				  and column_name in ('prompt', 'response', 'body', 'payload', 'secret')
				""", Integer.class);
		mvc.perform(get("/api/v1/ops/ai").session(welder)).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/ops/ai").session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.calls").value(3))
			.andExpect(jsonPath("$.promptTokens").value(2500))
			.andExpect(jsonPath("$.recent[0].model").value("gpt-5-mini"))
			.andExpect(jsonPath("$.steps[0].promptVersion").value("job_posting"))
			.andExpect(jsonPath("$.steps[0].calls").value(2))
			.andExpect(jsonPath("$.recent[0].promptVersion").value("job_posting"))
			.andExpect(jsonPath("$.note", containsString("not an invoice")))
			.andExpect(jsonPath("$.recent[0].userId").doesNotExist())
			.andExpect(jsonPath("$.generations.length()").value(1))
			.andExpect(jsonPath("$.generations[0].postingId").value(postingId))
			.andExpect(jsonPath("$.generations[0].calls").value(2))
			.andExpect(jsonPath("$.generations[0].stages.length()").value(2))
			.andExpect(jsonPath("$.generations[0].userId").doesNotExist());
		org.assertj.core.api.Assertions.assertThat(textColumns).isZero();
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
