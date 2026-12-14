package com.vettyou.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.vettyou.ai.OpenAiClient;
import com.vettyou.common.LineText;
import com.vettyou.matching.SourceLine;
import com.vettyou.tailor.EvidenceVectorStore;
import com.vettyou.tailor.RequirementItem;
import com.vettyou.tailor.VectorHit;

import tools.jackson.databind.json.JsonMapper;

/**
 * Two synthetic accounts in different professions. Neither record is a default, and neither can read the other.
 */
@SpringBootTest(properties = "spring.profiles.active=test")
@AutoConfigureMockMvc
@Testcontainers
class TenantIsolationTest {

	private static final String NURSE_LINE = "Cared for assigned patients on a medical unit and recorded medications.";

	private static final String WELDER_LINE = "Fabricated structural steel for commercial buildings and checked each weld.";

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
			DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@MockitoBean
	private OpenAiClient ai;

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JsonMapper json;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private EvidenceVectorStore vectors;

	@Test
	void aNurseAndAWelderCannotReadEachOthersRecords() throws Exception {
		String nurseEmail = "nurse-" + UUID.randomUUID() + "@example.com";
		String welderEmail = "welder-" + UUID.randomUUID() + "@example.com";
		MockHttpSession nurse = register(nurseEmail);
		MockHttpSession welder = register(welderEmail);

		String nurseJob = id(mvc.perform(post("/api/v1/experiences").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content(experience("County clinic", "Registered nurse", NURSE_LINE)))
			.andExpect(status().isCreated())
			.andReturn());
		String welderJob = id(mvc.perform(post("/api/v1/experiences").with(csrf())
			.session(welder)
			.contentType(MediaType.APPLICATION_JSON)
			.content(experience("City workshop", "Welder", WELDER_LINE)))
			.andExpect(status().isCreated())
			.andReturn());

		mvc.perform(get("/api/v1/experiences/" + welderJob).session(nurse)).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/experiences/" + nurseJob).session(welder)).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/experiences").session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].title").value("Registered nurse"));
		mvc.perform(get("/api/v1/experiences/" + nurseJob).session(nurse))
			.andExpect(jsonPath("$.body").value(NURSE_LINE));

		mvc.perform(post("/api/v1/educations").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"institution":"County college","credential":"ADN","fieldOfStudy":"Nursing","startDate":"2016-09-01","endDate":"2018-05-01"}
					"""))
			.andExpect(status().isCreated());
		mvc.perform(post("/api/v1/educations").with(csrf())
			.session(welder)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"institution":"Trade institute","credential":"Certificate","fieldOfStudy":"Welding","startDate":"2014-01-01","endDate":"2014-12-01"}
					"""))
			.andExpect(status().isCreated());
		mvc.perform(get("/api/v1/educations").session(nurse))
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].fieldOfStudy").value("Nursing"));
		mvc.perform(get("/api/v1/educations").session(welder))
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].fieldOfStudy").value("Welding"));

		String nurseProject = id(mvc.perform(post("/api/v1/projects/import").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"fileName":"unit.md","body":"# Medical unit\\n\\nCared for assigned patients on a medical unit."}
					"""))
			.andExpect(status().isCreated())
			.andReturn());
		mvc.perform(get("/api/v1/projects/" + nurseProject).session(welder)).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/projects").session(welder)).andExpect(jsonPath("$.length()").value(0));

		mvc.perform(post("/api/v1/knowledge").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content(knowledge("accomplishment", "Medication record", NURSE_LINE)))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.technologies").value(""))
			.andExpect(jsonPath("$.status").value("candidate"));
		mvc.perform(post("/api/v1/knowledge").with(csrf())
			.session(welder)
			.contentType(MediaType.APPLICATION_JSON)
			.content(knowledge("accomplishment", "Weld inspection", WELDER_LINE)))
			.andExpect(status().isCreated());
		mvc.perform(get("/api/v1/knowledge").session(nurse))
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].originalText").value(NURSE_LINE));
		mvc.perform(get("/api/v1/knowledge").session(welder))
			.andExpect(jsonPath("$[0].originalText").value(WELDER_LINE));

		String nurseApplication = id(mvc.perform(post("/api/v1/applications").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Registered nurse","company":"County clinic","pay":"","status":"applied","notes":"Sent the nursing resume"}
					"""))
			.andExpect(status().isCreated())
			.andReturn());
		mvc.perform(put("/api/v1/applications/" + nurseApplication).with(csrf())
			.session(welder)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Stolen","company":"","pay":"","status":"offer","notes":""}
					"""))
			.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/applications").session(welder)).andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void vectorSearchAndDeletionStayInsideTheAccount() throws Exception {
		String nurseEmail = "nurse-vec-" + UUID.randomUUID() + "@example.com";
		String welderEmail = "welder-vec-" + UUID.randomUUID() + "@example.com";
		register(nurseEmail);
		register(welderEmail);
		UUID nurseId = jdbc.queryForObject("select id from users where email = ?", UUID.class, nurseEmail);
		UUID welderId = jdbc.queryForObject("select id from users where email = ?", UUID.class, welderEmail);
		String nurseKey = LineText.sha256(NURSE_LINE);
		insertEmbedding(nurseId, nurseKey, NURSE_LINE, vector(0));
		insertEmbedding(welderId, nurseKey, WELDER_LINE, vector(1));
		insertEmbedding(welderId, LineText.sha256(WELDER_LINE), WELDER_LINE, vector(1));

		float[] query = new float[1536];
		query[0] = 1f;
		when(ai.embeddingsEnabled()).thenReturn(true);
		when(ai.embeddingModel()).thenReturn("text-embedding-3-small");
		when(ai.embed(any())).thenAnswer(invocation -> {
			List<?> inputs = invocation.getArgument(0);
			float[][] rows = new float[inputs.size()][];
			for (int i = 0; i < rows.length; i++) {
				rows[i] = query;
			}
			return rows;
		});

		List<VectorHit> hits = vectors.nearest(nurseId, List.of(new RequirementItem("R1", "required", "patient care", "patient care")),
				List.of(new SourceLine("E1", "job", "County clinic", "Registered nurse", "2020-01", NURSE_LINE, false)));
		assertThat(hits).extracting(VectorHit::text).containsExactly(NURSE_LINE);

		vectors.forget(nurseId, nurseKey);
		Integer nurseLeft = jdbc.queryForObject(
				"select count(*) from evidence_embeddings where user_id = ? and line_key = ?", Integer.class, nurseId, nurseKey);
		Integer welderLeft = jdbc.queryForObject(
				"select count(*) from evidence_embeddings where user_id = ? and line_key = ?", Integer.class, welderId, nurseKey);
		assertThat(nurseLeft).isZero();
		assertThat(welderLeft).isEqualTo(1);
	}

	private void insertEmbedding(UUID userId, String lineKey, String text, String vector) {
		jdbc.update("""
				INSERT INTO evidence_embeddings (id, user_id, line_key, kind, line_text, embedding)
				VALUES (?, ?, ?, 'job', ?, cast(? as vector))
				""", UUID.randomUUID(), userId, lineKey, text, vector);
	}

	private static String vector(int hot) {
		StringBuilder text = new StringBuilder(1536 * 2);
		text.append('[');
		for (int i = 0; i < 1536; i++) {
			if (i > 0) {
				text.append(',');
			}
			text.append(i == hot ? '1' : '0');
		}
		return text.append(']').toString();
	}

	private MockHttpSession register(String email) throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/auth/register").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"password\":\"password1\"}"))
			.andExpect(status().isCreated())
			.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

	private String id(MvcResult result) throws Exception {
		return json.readTree(result.getResponse().getContentAsString()).get("id").asString();
	}

	private static String experience(String employer, String title, String body) {
		return """
				{"employer":"%s","title":"%s","location":"","startDate":"2020-01-01","endDate":"2024-01-01","current":false,"body":"%s"}
				""".formatted(employer, title, body);
	}

	private static String knowledge(String type, String title, String text) {
		return """
				{"sourceType":"%s","employer":"","title":"%s","startDate":null,"endDate":null,"originalText":"%s","technologies":""}
				""".formatted(type, title, text);
	}

}
