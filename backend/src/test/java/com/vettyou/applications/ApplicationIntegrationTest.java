package com.vettyou.applications;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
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
class ApplicationIntegrationTest {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JsonMapper json;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void applicationsStayWithTheOwner() throws Exception {
		MockHttpSession owner = register("owner-" + UUID.randomUUID() + "@example.com");
		MockHttpSession other = register("other-" + UUID.randomUUID() + "@example.com");

		MvcResult created = mvc.perform(post("/api/v1/applications").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Junior engineer","company":"Acme","pay":"$120,000","status":"applied","notes":"Sent Friday"}
					"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.title").value("Junior engineer"))
			.andExpect(jsonPath("$.pay").value("$120,000"))
			.andExpect(jsonPath("$.status").value("applied"))
			.andExpect(jsonPath("$.estimate").value(nullValue()))
			.andExpect(jsonPath("$.events.length()").value(1))
			.andReturn();
		String id = json.readTree(created.getResponse().getContentAsString()).get("id").asString();

		mvc.perform(get("/api/v1/applications").session(other))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));
		mvc.perform(put("/api/v1/applications/" + id).with(csrf())
			.session(other)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"title\":\"Stolen\",\"status\":\"offer\"}"))
			.andExpect(status().isNotFound());
		mvc.perform(delete("/api/v1/applications/" + id).with(csrf()).session(other))
			.andExpect(status().isNotFound());

		mvc.perform(put("/api/v1/applications/" + id).with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Junior engineer","company":"Acme","status":"bogus"}
					"""))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.fieldErrors[0].field").value("status"));

		mvc.perform(put("/api/v1/applications/" + id).with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Junior engineer","company":"Acme","status":"interview","notes":"Phone screen Tuesday"}
					"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("interview"))
			.andExpect(jsonPath("$.events.length()").value(2));

		mvc.perform(post("/api/v1/applications").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Later role","company":"Beta","status":"draft"}
					"""))
			.andExpect(status().isCreated());

		mvc.perform(get("/api/v1/applications").session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[0].title").value("Later role"))
			.andExpect(jsonPath("$[1].company").value("Acme"))
			.andExpect(jsonPath("$[1].pay").value("$120,000"))
			.andExpect(jsonPath("$[1].status").value("interview"));
	}

	@Test
	void historyImportCreatesPostingsWithoutCrossingAccounts() throws Exception {
		MockHttpSession owner = register("history-owner-" + UUID.randomUUID() + "@example.com");
		MockHttpSession other = register("history-other-" + UUID.randomUUID() + "@example.com");

		MvcResult imported = mvc.perform(post("/api/v1/applications/history").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"jobs":[
					  {"company":"L3Harris Technologies","jobTitle":"Specialist Software Engineer","location":"Anaheim, CA","salaryMin":97000,"salaryMax":180000,"salaryCurrency":"USD","salaryUnit":"year","jobDescription":"Preferred additional skills: Python or C#.","technicalRequirements":"Safety-critical software","source":"screenshot","descriptionCompleteness":"partial verbatim excerpt"},
					  {"company":"Unknown employer","jobTitle":"Flight Software Engineer","location":"Redondo Beach, CA","salaryMin":75,"salaryMax":100,"salaryUnit":"hour","jobDescription":"Active Secret clearance required.","descriptionCompleteness":"summary"},
					  {"company":"TRM Labs","jobTitle":"Role title unavailable","descriptionCompleteness":"reference only"},
					  {"company":"L3Harris Technologies","jobTitle":"Specialist Software Engineer","salaryMin":97000,"salaryMax":180000,"salaryUnit":"year","jobDescription":"Duplicate."}
					]}
					"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.imported").value(2))
			.andExpect(jsonPath("$.skipped").value(2))
			.andExpect(jsonPath("$.applications.length()").value(2))
			.andExpect(jsonPath("$.applications[0].title").value("Specialist Software Engineer"))
			.andExpect(jsonPath("$.applications[0].company").value("L3Harris Technologies"))
			.andExpect(jsonPath("$.applications[0].pay").value("$97,000 – $180,000"))
			.andExpect(jsonPath("$.applications[0].status").value("draft"))
			.andExpect(jsonPath("$.applications[0].postingId").isNotEmpty())
			.andExpect(jsonPath("$.applications[1].company").value(""))
			.andExpect(jsonPath("$.applications[1].pay").value("$75 – $100 per hour"))
			.andReturn();

		String postingId = json.readTree(imported.getResponse().getContentAsString())
			.get("applications")
			.get(0)
			.get("postingId")
			.asString();

		mvc.perform(get("/api/v1/jobs/" + postingId).session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("ready"))
			.andExpect(jsonPath("$.reader").value("history"))
			.andExpect(jsonPath("$.pay").value("$97,000 – $180,000"))
			.andExpect(jsonPath("$.score.total").value(nullValue()))
			.andExpect(jsonPath("$.body").value(containsString("Preferred additional skills")));
		mvc.perform(get("/api/v1/jobs/" + postingId).session(other)).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/applications").session(other))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));
		mvc.perform(post("/api/v1/applications/history").with(csrf())
			.session(other)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"jobs":[{"company":"L3Harris Technologies","jobTitle":"Specialist Software Engineer","salaryMin":97000,"salaryMax":180000,"salaryUnit":"year","jobDescription":"Should stay with this account."}]}
					"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.imported").value(1));
		mvc.perform(get("/api/v1/applications").session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(2));
	}

	@Test
	void snapshotStaysFixedAndUnansweredStaysOutOfTheRate() throws Exception {
		String nurseEmail = "nurse-snap-" + UUID.randomUUID() + "@example.com";
		String welderEmail = "welder-snap-" + UUID.randomUUID() + "@example.com";
		MockHttpSession nurse = register(nurseEmail);
		MockHttpSession welder = register(welderEmail);
		MvcResult imported = mvc.perform(post("/api/v1/applications/history").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"jobs":[{"company":"County Clinic","jobTitle":"Nurse","salaryMin":32,"salaryMax":36,"salaryUnit":"hour","jobDescription":"Provide wound care on the medical unit."}]}
					"""))
			.andExpect(status().isOk())
			.andReturn();
		var importedBody = json.readTree(imported.getResponse().getContentAsString());
		String postingId = importedBody.get("applications").get(0).get("postingId").asString();
		String applicationId = importedBody.get("applications").get(0).get("id").asString();
		UUID userId = jdbc.queryForObject("select id from users where email = ?", UUID.class, nurseEmail);
		jdbc.update("""
				insert into tailored_resumes (id, user_id, posting_id, version, template, snapshot, plain_text, pdf, pdf_sha256, sources_hash, total)
				values (?, ?, ?, 1, 'ats-first', '{}', 'Wound care on a medical unit.', ?, 'sha-1', 'sources-1', 64)
				""", UUID.randomUUID(), userId, UUID.fromString(postingId), new byte[] { '%', 'P', 'D', 'F' });
		mvc.perform(put("/api/v1/applications/" + applicationId).with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Nurse","company":"County Clinic","location":"","pay":"$32 to $36 per hour","status":"applied","postingId":"%s","appliedAt":"2026-12-14T16:00:00Z","notes":""}
					""".formatted(postingId)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.estimate").value(64))
			.andExpect(jsonPath("$.sentResumeVersion").value(1))
			.andExpect(jsonPath("$.snappedAt").isNotEmpty());
		jdbc.update("""
				insert into tailored_resumes (id, user_id, posting_id, version, template, snapshot, plain_text, pdf, pdf_sha256, sources_hash, total)
				values (?, ?, ?, 2, 'ats-first', '{}', 'Later draft.', ?, 'sha-2', 'sources-2', 90)
				""", UUID.randomUUID(), userId, UUID.fromString(postingId), new byte[] { '%', 'P', 'D', 'F' });
		mvc.perform(get("/api/v1/applications").session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.id == '" + applicationId + "')].estimate").value(contains(64)));
		String letter = letter(nurse, "I am writing about the nurse role.");
		mvc.perform(post("/api/v1/applications").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Nurse","company":"County Clinic","location":"","pay":"","status":"applied","appliedAt":"2026-12-14T16:00:00Z","notes":"","coverLetterId":"%s"}
					""".formatted(letter)))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.coverLetterId").value(letter))
			.andExpect(jsonPath("$.estimate").value(nullValue()));
		mvc.perform(post("/api/v1/knowledge/" + letter + "/decision").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"decision\":\"rejected\"}"))
			.andExpect(status().isOk());
		mvc.perform(post("/api/v1/applications").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Nurse","company":"Other clinic","location":"","pay":"","status":"applied","appliedAt":"2026-12-14T16:00:00Z","notes":"","coverLetterId":"%s"}
					""".formatted(letter)))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.fieldErrors[0].field").value("coverLetterId"));
		MvcResult skill = mvc.perform(post("/api/v1/knowledge").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"sourceType":"skill","employer":"County Clinic","title":"Wound care","originalText":"I provided wound care on a medical unit.","technologies":"","setting":"professional"}
					"""))
			.andExpect(status().isCreated())
			.andReturn();
		String skillId = json.readTree(skill.getResponse().getContentAsString()).get("id").asString();
		mvc.perform(post("/api/v1/applications").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Nurse","company":"County Clinic","location":"","pay":"","status":"applied","appliedAt":"2026-12-14T16:00:00Z","notes":"","coverLetterId":"%s"}
					""".formatted(skillId)))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.fieldErrors[0].field").value("coverLetterId"));
		String welderLetter = letter(welder, "I am writing about the welding role.");
		mvc.perform(post("/api/v1/applications").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Nurse","company":"County Clinic","location":"","pay":"","status":"applied","appliedAt":"2026-12-14T16:00:00Z","notes":"","coverLetterId":"%s"}
					""".formatted(welderLetter)))
			.andExpect(status().isNotFound());
		mvc.perform(post("/api/v1/applications").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Welder","company":"Shop","location":"","pay":"","status":"rejected","appliedAt":"2026-12-01T16:00:00Z","notes":""}
					"""))
			.andExpect(status().isCreated());
		mvc.perform(post("/api/v1/applications").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Nurse","company":"Quiet clinic","location":"","pay":"","status":"no_reply","appliedAt":"2026-11-01T16:00:00Z","notes":""}
					"""))
			.andExpect(status().isCreated());
		mvc.perform(get("/api/v1/applications/summary").session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.counts.applied").value(2))
			.andExpect(jsonPath("$.counts.rejected").value(1))
			.andExpect(jsonPath("$.unanswered").value(1))
			.andExpect(jsonPath("$.rejectionRate").value(100))
			.andExpect(jsonPath("$.note", containsString("do not show why an employer decided")));
		mvc.perform(get("/api/v1/applications/summary").session(welder))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.counts.rejected").value(0))
			.andExpect(jsonPath("$.unanswered").value(0))
			.andExpect(jsonPath("$.rejectionRate").value(nullValue()));
		mvc.perform(get("/api/v1/applications").session(welder)).andExpect(jsonPath("$.length()").value(0));
	}

	private String letter(MockHttpSession session, String text) throws Exception {
		MvcResult created = mvc.perform(post("/api/v1/knowledge").with(csrf())
			.session(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"sourceType":"cover_letter","employer":"County Clinic","title":"Letter","originalText":"%s","technologies":"","setting":"professional"}
					""".formatted(text)))
			.andExpect(status().isCreated())
			.andReturn();
		return json.readTree(created.getResponse().getContentAsString()).get("id").asString();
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
