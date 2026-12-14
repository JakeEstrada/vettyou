package com.vettyou.insights;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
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

@SpringBootTest(properties = "spring.profiles.active=test")
@AutoConfigureMockMvc
@Testcontainers
class LearningIntegrationTest {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
			DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void gapsStayWithTheAccountAndAMarkIsNotEvidence() throws Exception {
		String nurseEmail = "nurse-learn-" + UUID.randomUUID() + "@example.com";
		String welderEmail = "welder-learn-" + UUID.randomUUID() + "@example.com";
		MockHttpSession nurse = register(nurseEmail);
		MockHttpSession welder = register(welderEmail);
		UUID nurseId = jdbc.queryForObject("select id from users where email = ?", UUID.class, nurseEmail);
		UUID welderId = jdbc.queryForObject("select id from users where email = ?", UUID.class, welderEmail);
		UUID clinic = posting(nurseId, "Nurse", "County Clinic", "Provide wound care on the medical unit.");
		UUID second = posting(nurseId, "Nurse", "Night clinic", "Provide wound care on the night shift.");
		requirement(nurseId, clinic, "wound care", "required", null, "none");
		requirement(nurseId, second, "wound care", "required", null, "unclear");
		requirement(nurseId, clinic, "sterile technique", "preferred", null, "none");
		requirement(nurseId, clinic, "patient charting", "required", null, "direct");
		requirement(nurseId, clinic, "iv therapy", "required", "meets", "none");
		requirement(nurseId, clinic, "shift report", "required", "gap", "direct");
		requirement(welderId, posting(welderId, "Welder", "Shop", "Weld with MIG."), "mig welding", "preferred", null, "none");

		mvc.perform(get("/api/v1/learning").session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.gaps.length()").value(3))
			.andExpect(jsonPath("$.gaps[0].skill").value("wound care"))
			.andExpect(jsonPath("$.gaps[0].importance").value("required"))
			.andExpect(jsonPath("$.gaps[0].postings").value(2))
			.andExpect(jsonPath("$.gaps[0].mark").value(nullValue()))
			.andExpect(jsonPath("$.gaps[1].skill").value("shift report"))
			.andExpect(jsonPath("$.gaps[2].skill").value("sterile technique"))
			.andExpect(jsonPath("$.gaps[2].importance").value("preferred"))
			.andExpect(jsonPath("$.note", containsString("not experience")))
			.andExpect(jsonPath("$.gaps[?(@.skill == 'patient charting')]").isEmpty())
			.andExpect(jsonPath("$.gaps[?(@.skill == 'mig welding')]").isEmpty())
			.andExpect(jsonPath("$.gaps[?(@.skill == 'iv therapy')]").isEmpty());
		mvc.perform(get("/api/v1/learning").session(welder))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.gaps.length()").value(1))
			.andExpect(jsonPath("$.gaps[0].skill").value("mig welding"));
		mvc.perform(put("/api/v1/learning").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"skill\":\"wound care\",\"importance\":\"required\",\"status\":\"learning\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.mark").value("learning"));
		mvc.perform(get("/api/v1/knowledge").session(nurse)).andExpect(jsonPath("$.length()").value(0));
		mvc.perform(put("/api/v1/learning").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"skill\":\"wound care\",\"importance\":\"required\",\"status\":\"completed\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.mark").value("completed"));
		mvc.perform(get("/api/v1/knowledge").session(nurse)).andExpect(jsonPath("$.length()").value(0));
		mvc.perform(get("/api/v1/learning").session(welder)).andExpect(jsonPath("$.gaps[0].mark").value(nullValue()));
		mvc.perform(put("/api/v1/learning").with(csrf())
			.session(welder)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"skill\":\"wound care\",\"importance\":\"required\",\"status\":\"learning\"}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.fieldErrors[0].field").value("skill"));
		mvc.perform(get("/api/v1/learning").session(nurse)).andExpect(jsonPath("$.gaps[0].mark").value("completed"));
	}

	private UUID posting(UUID userId, String title, String company, String body) {
		UUID id = UUID.randomUUID();
		jdbc.update("insert into job_postings (id, user_id, title, company, body, status) values (?, ?, ?, ?, ?, 'ready')",
				id, userId, title, company, body);
		return id;
	}

	private void requirement(UUID userId, UUID postingId, String skill, String importance, String answer, String support) {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				insert into job_requirements (id, user_id, posting_id, position, skill, importance, category, quote, answer)
				values (?, ?, ?, 0, ?, ?, 'domain', ?, ?)
				""", id, userId, postingId, skill, importance, skill, answer);
		jdbc.update("""
				insert into job_requirement_parts (id, user_id, requirement_id, position, text, concept, support)
				values (?, ?, ?, 0, ?, ?, ?)
				""", UUID.randomUUID(), userId, id, skill, skill, support);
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
