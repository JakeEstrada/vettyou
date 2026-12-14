package com.vettyou.tailor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.vettyou.common.LineText;
import com.vettyou.matching.SourceLine;

@SpringBootTest(properties = "spring.profiles.active=test")
@AutoConfigureMockMvc
@Testcontainers
class HybridRetrievalTest {

	private static final String JAVA = "Wrote Java services for the clinic schedule.";

	private static final String JAVASCRIPT = "Wrote JavaScript for the clinic schedule.";

	private static final String NURSE = "Cared for assigned patients on a medical unit and recorded medications.";

	private static final String WELDER = "Fabricated structural steel for commercial buildings and checked each weld.";

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
			DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private HybridRetrieval retrieval;

	@Test
	void searchStaysInsideTheAccountAndKeepsCollidingNamesDistinct() throws Exception {
		String nurseEmail = "nurse-search-" + UUID.randomUUID() + "@example.com";
		String welderEmail = "welder-search-" + UUID.randomUUID() + "@example.com";
		register(nurseEmail);
		register(welderEmail);
		UUID nurseId = jdbc.queryForObject("select id from users where email = ?", UUID.class, nurseEmail);
		UUID welderId = jdbc.queryForObject("select id from users where email = ?", UUID.class, welderEmail);
		insert(nurseId, JAVA);
		insert(nurseId, JAVASCRIPT);
		insert(nurseId, NURSE);
		insert(welderId, WELDER);

		List<VectorHit> javaHits = retrieval.search(nurseId, List.of(new RequirementItem("R1", "required", "Java", "Java")),
				List.of(line("E1", JAVA), line("E2", JAVASCRIPT)));
		assertThat(javaHits).extracting(VectorHit::text).containsExactly(JAVA);
		assertThat(javaHits.get(0).reason()).contains("exact token").contains("Java");

		List<VectorHit> professional = retrieval.search(nurseId,
				List.of(new RequirementItem("R3", "required", "Java", "Java")),
				List.of(line("E1", JAVA),
						new SourceLine("E9", "project", "", "Course", "", "Wrote Java services for a course project.", false,
								null, "academic")),
				new RetrievalFilter(java.util.Set.of(), java.util.Set.of("professional")));
		assertThat(professional).extracting(VectorHit::text).containsExactly(JAVA);

		List<VectorHit> nurseHits = retrieval.search(nurseId,
				List.of(new RequirementItem("R2", "required", "patients", "patients")), List.of(line("E3", NURSE), line("E4", WELDER)));
		assertThat(nurseHits).extracting(VectorHit::text).containsExactly(NURSE);

		List<VectorHit> welderHits = retrieval.search(welderId,
				List.of(new RequirementItem("R1", "required", "weld", "weld")),
				List.of(line("E1", NURSE), line("E2", WELDER)));
		assertThat(welderHits).extracting(VectorHit::text).containsExactly(WELDER);
	}

	private void insert(UUID userId, String text) {
		jdbc.update("""
				INSERT INTO evidence_embeddings (id, user_id, line_key, kind, line_text, embedding)
				VALUES (?, ?, ?, 'job', ?, cast(? as vector))
				""", UUID.randomUUID(), userId, LineText.sha256(text), text, vector());
	}

	private static String vector() {
		StringBuilder text = new StringBuilder("[");
		for (int i = 0; i < 1536; i++) {
			if (i > 0) {
				text.append(',');
			}
			text.append('0');
		}
		return text.append(']').toString();
	}

	private static SourceLine line(String id, String text) {
		return new SourceLine(id, "job", "Sample", "Role", "", text, false);
	}

	private void register(String email) throws Exception {
		mvc.perform(post("/api/v1/auth/register").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"password\":\"password1\"}"))
			.andExpect(status().isCreated());
	}

}
