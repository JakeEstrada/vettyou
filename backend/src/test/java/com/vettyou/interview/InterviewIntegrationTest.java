package com.vettyou.interview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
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

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "spring.profiles.active=test")
@AutoConfigureMockMvc
@Testcontainers
class InterviewIntegrationTest {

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
	void answeringStaysACandidateAndDoesNotChangeTheScore() throws Exception {
		String nurseEmail = "interview-nurse-" + UUID.randomUUID() + "@example.com";
		String welderEmail = "interview-welder-" + UUID.randomUUID() + "@example.com";
		MockHttpSession nurse = register(nurseEmail);
		MockHttpSession welder = register(welderEmail);
		UUID nurseId = userId(nurseEmail);
		UUID welderId = userId(welderEmail);
		UUID nursePosting = posting(nurseId, "Provide wound care on the unit.");
		UUID welderPosting = posting(welderId, "Inspect welds on structural steel.");
		requirement(nurseId, nursePosting, "Wound care", "Provide wound care");
		requirement(welderId, welderPosting, "Weld inspection", "Inspect welds");
		tailorPartial(nurseId, nursePosting);

		mvc.perform(get("/api/v1/jobs/" + nursePosting + "/interview").session(welder)).andExpect(status().isNotFound());

		int nurseBefore = score(nurse, nursePosting);
		int welderBefore = score(welder, welderPosting);
		MvcResult opened = mvc.perform(post("/api/v1/jobs/" + nursePosting + "/interview").with(csrf()).session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andReturn();
		JsonNode questions = json.readTree(opened.getResponse().getContentAsString());
		String woundId = idFor(questions, "missing");
		String medsId = idFor(questions, "partial");

		MvcResult answered = mvc
			.perform(post("/api/v1/jobs/" + nursePosting + "/interview/" + woundId + "/answers").with(csrf())
				.session(nurse)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"setting":"professional","originalText":"I provided wound care on a medical unit."}
						"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("answered"))
			.andExpect(jsonPath("$.knowledgeStatus").value("candidate"))
			.andExpect(jsonPath("$.setting").value("professional"))
			.andReturn();
		String entryId = json.readTree(answered.getResponse().getContentAsString()).get("knowledgeEntryId").asString();

		assertThat(score(nurse, nursePosting)).isEqualTo(nurseBefore);
		String storedAnswer = jdbc.queryForObject("select answer from job_requirements where posting_id = ?", String.class,
				nursePosting);
		assertThat(storedAnswer).isNull();
		String matches = jdbc.queryForObject("select matches from tailor_runs where posting_id = ?", String.class, nursePosting);
		assertThat(matches).doesNotContain("medical unit");

		mvc.perform(post("/api/v1/jobs/" + nursePosting + "/interview/" + woundId + "/answers").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"setting":"professional","originalText":"I provided wound care on a medical unit."}
					"""))
			.andExpect(status().isConflict());
		mvc.perform(post("/api/v1/jobs/" + nursePosting + "/interview/" + medsId + "/dismissal").with(csrf()).session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("dismissed"));
		Integer medicationNotes = jdbc.queryForObject(
				"select count(*) from knowledge_entries where user_id = ? and original_text ilike '%medication%'",
				Integer.class, nurseId);
		assertThat(medicationNotes).isZero();

		mvc.perform(get("/api/v1/knowledge").session(welder))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.originalText == 'I provided wound care on a medical unit.')]").doesNotExist());

		mvc.perform(post("/api/v1/knowledge/" + entryId + "/decision").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"decision\":\"approved\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("approved"));
		assertThat(score(nurse, nursePosting)).isGreaterThan(nurseBefore);

		MvcResult welderOpened = mvc
			.perform(post("/api/v1/jobs/" + welderPosting + "/interview").with(csrf()).session(welder))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(1)))
			.andReturn();
		String weldId = json.readTree(welderOpened.getResponse().getContentAsString()).get(0).get("id").asString();
		MvcResult weldAnswer = mvc
			.perform(post("/api/v1/jobs/" + welderPosting + "/interview/" + weldId + "/answers").with(csrf())
				.session(welder)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"setting":"theoretical","originalText":"I read about weld inspection in a manual."}
						"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.knowledgeStatus").value("candidate"))
			.andReturn();
		String weldEntry = json.readTree(weldAnswer.getResponse().getContentAsString()).get("knowledgeEntryId").asString();
		assertThat(score(welder, welderPosting)).isEqualTo(welderBefore);
		mvc.perform(post("/api/v1/knowledge/" + weldEntry + "/decision").with(csrf())
			.session(welder)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"decision\":\"approved\"}"))
			.andExpect(status().isOk());
		assertThat(score(welder, welderPosting)).isEqualTo(welderBefore);
		mvc.perform(get("/api/v1/knowledge").session(nurse))
			.andExpect(jsonPath("$[?(@.originalText == 'I read about weld inspection in a manual.')]").doesNotExist());
	}

	private int score(MockHttpSession session, UUID postingId) throws Exception {
		MvcResult result = mvc.perform(get("/api/v1/jobs/" + postingId).session(session)).andExpect(status().isOk()).andReturn();
		return json.readTree(result.getResponse().getContentAsString()).get("score").get("total").asInt();
	}

	private static String idFor(JsonNode questions, String support) {
		for (JsonNode question : questions) {
			if (support.equals(question.get("support").asString())) {
				return question.get("id").asString();
			}
		}
		throw new AssertionError(support);
	}

	private UUID posting(UUID userId, String body) {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO job_postings (id, user_id, title, company, body, status, reader, matcher, evidence_hash, error)
				VALUES (?, ?, '', '', ?, 'ready', 'rules', '', '', '')
				""", id, userId, body);
		return id;
	}

	private void requirement(UUID userId, UUID postingId, String skill, String quote) {
		UUID requirementId = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO job_requirements
				    (id, user_id, posting_id, position, skill, importance, category, quote, kind, logic)
				VALUES (?, ?, ?, 0, ?, 'required', 'clinical', ?, 'qualification', 'all')
				""", requirementId, userId, postingId, skill, quote);
		jdbc.update("""
				INSERT INTO job_requirement_parts (id, user_id, requirement_id, position, text, concept, reason)
				VALUES (?, ?, ?, 0, ?, ?, '')
				""", UUID.randomUUID(), userId, requirementId, skill, skill.toLowerCase());
	}

	private void tailorPartial(UUID userId, UUID postingId) {
		jdbc.update("""
				INSERT INTO tailor_runs (id, user_id, posting_id, status, analysis, matches, nearest)
				VALUES (?, ?, ?, 'matched', ?, ?, '')
				""", UUID.randomUUID(), userId, postingId, """
				[{"id":"meds","group":"required","text":"Medication administration","quote":"Administer medications on a medical unit"}]
				""", """
				[{"requirementId":"meds","support":"partial","explanation":"Charting only.","evidence":[]}]
				""");
	}

	private UUID userId(String email) {
		return jdbc.queryForObject("select id from users where email = ?", UUID.class, email);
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
