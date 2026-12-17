package com.vettyou.tailor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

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

import com.vettyou.ai.OpenAiClient;
import com.vettyou.matching.EvidenceCatalog;
import com.vettyou.matching.SourceLine;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "spring.profiles.active=test")
@AutoConfigureMockMvc
@Testcontainers
class TailorRunIntegrationTest {

	private static final String POSTING = """
			Search Engineer at Northwind
			Required: Build semantic search for the catalog
			Required: Elasticsearch experience
			Required: Python or Java
			Preferred: Write design docs for the team
			""";

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JsonMapper json;

	@Autowired
	private EvidenceCatalog evidence;

	@Autowired
	private org.springframework.jdbc.core.JdbcTemplate jdbc;

	@MockitoBean
	private OpenAiClient ai;

	@Test
	void ownerSeesTheMatchTableThenARevisedDraftAndAnotherUserCannot() throws Exception {
		AtomicReference<String> searchId = new AtomicReference<>("E1");
		AtomicReference<String> docsId = new AtomicReference<>("E2");
		when(ai.enabled()).thenReturn(true);
		when(ai.embeddingsEnabled()).thenReturn(true);
		when(ai.model()).thenReturn("test-model");
		when(ai.embeddingModel()).thenReturn("text-embedding-3-small");
		when(ai.embed(any())).thenAnswer(invocation -> {
			List<String> inputs = invocation.getArgument(0);
			float[][] vectors = new float[inputs.size()][];
			for (int i = 0; i < inputs.size(); i++) {
				vectors[i] = axis(inputs.get(i));
			}
			return vectors;
		});
		when(ai.structured(anyString(), anyString(), anyString(), any())).thenAnswer(invocation -> {
			String schema = invocation.getArgument(2);
			String user = invocation.getArgument(1);
			return json.readTree(switch (schema) {
				case "job_analysis" -> analysis();
				case "evidence_map" -> matches(searchId.get(), docsId.get());
				case "resume_draft" -> user.contains("omitted") ? revised(searchId.get(), docsId.get())
						: firstDraft(searchId.get());
				case "draft_review" -> user.contains("Ran Elasticsearch") ? review(docsId.get()) : cleanReview();
				default -> "{\"title\":\"Search Engineer\",\"company\":\"Northwind\",\"requirements\":[]}";
			});
		});

		MockHttpSession owner = register("tailor-owner-" + UUID.randomUUID() + "@example.com");
		MockHttpSession other = register("tailor-other-" + UUID.randomUUID() + "@example.com");
		mvc.perform(post("/api/v1/experiences").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"employer":"Northwind","title":"Search Engineer","location":"","startDate":"2020-01-01","endDate":null,"current":true,"body":"Built a semantic search feature for the product catalog.\\nWrote design docs for the team before each release."}
					"""))
			.andExpect(status().isCreated());
		for (SourceLine line : evidence.lines(userId(owner))) {
			if (line.text().contains("semantic search")) {
				searchId.set(line.id());
			}
			if (line.text().contains("design docs")) {
				docsId.set(line.id());
			}
		}

		MvcResult createdJob = mvc.perform(post("/api/v1/jobs").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(java.util.Map.of("body", POSTING))))
			.andExpect(status().isAccepted())
			.andReturn();
		String postingId = json.readTree(createdJob.getResponse().getContentAsString()).get("id").asString();
		mvc.perform(post("/api/v1/jobs/" + postingId + "/tailor-runs").with(csrf()).session(other))
			.andExpect(status().isNotFound());

		MvcResult started = mvc.perform(post("/api/v1/jobs/" + postingId + "/tailor-runs").with(csrf()).session(owner))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.status").value("analyzing"))
			.andReturn();
		String runId = json.readTree(started.getResponse().getContentAsString()).get("id").asString();
		mvc.perform(get("/api/v1/tailor-runs/" + runId).session(other)).andExpect(status().isNotFound());

		JsonNode matched = waitFor(owner, runId, "matched");
		assertThat(matched.get("matches").toString()).contains("semantic search");
		assertThat(matched.get("matches").toString()).contains("supported");
		assertThat(matched.get("matches").toString()).contains("Elasticsearch");
		assertThat(matched.get("matches").toString()).contains("missing");
		assertThat(matched.get("matches").toString()).contains("Python or Java");
		assertThat(matched.get("records").get("required").get("possible").asDouble()).isEqualTo(3);
		assertThat(matched.get("records").get("required").get("earned").asDouble()).isEqualTo(1);
		assertThat(nearestText(matched, "semantic search")).contains("semantic search feature");
		assertThat(nearestText(matched, "design docs")).contains("design docs");
		assertThat(nearestText(matched, "Elasticsearch")).isEqualTo("[]");
		assertThat(nearestText(matched, "Python or Java")).isEqualTo("[]");

		mvc.perform(post("/api/v1/tailor-runs/" + runId + "/drafts").with(csrf()).session(owner))
			.andExpect(status().isAccepted());
		JsonNode ready = waitFor(owner, runId, "ready");
		assertThat(ready.get("drafts")).hasSize(2);
		assertThat(ready.get("drafts").get(0).get("draft").get("preferred").get("earned").asDouble()).isEqualTo(0);
		assertThat(ready.get("drafts").get(1).get("draft").get("preferred").get("earned").asDouble()).isEqualTo(1);
		assertThat(ready.get("drafts").get(1).get("records").get("required").get("earned").asDouble()).isEqualTo(1);
		assertThat(ready.get("drafts").get(1).get("records").get("required").get("possible").asDouble()).isEqualTo(3);
		assertThat(ready.get("drafts").get(0).get("findings").toString()).contains("omitted");
		assertThat(ready.get("drafts").get(0).get("findings").toString()).contains("unsupported");

		waitForResume(owner, postingId);
		mvc.perform(post("/api/v1/tailor-runs/" + runId + "/drafts/2/resume").with(csrf()).session(other))
			.andExpect(status().isNotFound());
		mvc.perform(post("/api/v1/tailor-runs/" + runId + "/drafts/9/resume").with(csrf()).session(owner))
			.andExpect(status().isNotFound());
		MvcResult printed = mvc.perform(post("/api/v1/tailor-runs/" + runId + "/drafts/2/resume").with(csrf())
			.session(owner))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.origin").value("ai"))
			.andExpect(jsonPath("$.tailorRunId").value(runId))
			.andExpect(jsonPath("$.draftVersion").value(2))
			.andExpect(jsonPath("$.score.label").value(org.hamcrest.Matchers.containsString("Vettyou")))
			.andReturn();
		JsonNode aiVersion = json.readTree(printed.getResponse().getContentAsString());
		String aiResumeId = aiVersion.get("id").asString();
		assertThat(aiVersion.get("plainText").asString()).contains("Wrote design docs for the team before each release.");
		assertThat(aiVersion.get("plainText").asString()).doesNotContain("Elasticsearch");
		mvc.perform(get("/api/v1/jobs/" + postingId + "/resumes/" + aiResumeId + "/resume.pdf").session(owner))
			.andExpect(status().isOk());

		MvcResult shown = mvc.perform(get("/api/v1/jobs/" + postingId + "/resumes/" + aiResumeId + "/evidence")
			.session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.origin").value("ai"))
			.andReturn();
		JsonNode trail = json.readTree(shown.getResponse().getContentAsString());
		assertThat(trail.get("printed")).hasSize(2);
		for (JsonNode bullet : trail.get("printed")) {
			assertThat(bullet.get("sources")).isNotEmpty();
			JsonNode proof = bullet.get("sources").get(0);
			assertThat(proof.get("status").asString()).isEqualTo("confirmed");
			assertThat(proof.get("sourceVersion").asString()).contains("Job write-up version 1");
			assertThat(proof.get("quote").asString()).isNotBlank();
		}
		mvc.perform(get("/api/v1/jobs/" + postingId + "/resumes/" + aiResumeId + "/evidence").session(other))
			.andExpect(status().isNotFound());

		mvc.perform(get("/api/v1/jobs/" + postingId + "/package").session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.aiAvailable").value(true))
			.andExpect(jsonPath("$.aiRun.id").value(runId))
			.andExpect(jsonPath("$.aiRun.printed[0]").value(2))
			.andExpect(jsonPath("$.coverage.origin").value("ai"))
			.andExpect(jsonPath("$.versions[0].origin").value("ai"));
		mvc.perform(get("/api/v1/jobs/" + postingId + "/tailor-runs/latest").session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(runId));
		mvc.perform(get("/api/v1/jobs/" + postingId + "/tailor-runs/latest").session(other))
			.andExpect(status().isNotFound());

		mvc.perform(post("/api/v1/tailor-runs/" + runId + "/cancel").with(csrf()).session(owner))
			.andExpect(status().isConflict());
		mvc.perform(post("/api/v1/tailor-runs/" + runId + "/retry").with(csrf()).session(owner))
			.andExpect(status().isConflict());
		jdbc.update("update tailor_runs set status = 'writing' where id = ?", UUID.fromString(runId));
		mvc.perform(post("/api/v1/jobs/" + postingId + "/tailor-runs").with(csrf()).session(owner))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.id").value(runId))
			.andExpect(jsonPath("$.status").value("writing"));
		mvc.perform(post("/api/v1/tailor-runs/" + runId + "/cancel").with(csrf()).session(other))
			.andExpect(status().isNotFound());
		mvc.perform(post("/api/v1/tailor-runs/" + runId + "/cancel").with(csrf()).session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("ready"))
			.andExpect(jsonPath("$.drafts.length()").value(2));
		jdbc.update("update tailor_runs set status = 'failed', error = 'Timed out' where id = ?",
				UUID.fromString(runId));
		mvc.perform(post("/api/v1/tailor-runs/" + runId + "/retry").with(csrf()).session(other))
			.andExpect(status().isNotFound());
		mvc.perform(post("/api/v1/tailor-runs/" + runId + "/retry").with(csrf()).session(owner))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.status").value("ready"))
			.andExpect(jsonPath("$.drafts.length()").value(2));
		Integer runs = jdbc.queryForObject("select count(*) from tailor_runs where posting_id = ?", Integer.class,
				UUID.fromString(postingId));
		assertThat(runs).isEqualTo(1);
	}

	@Test
	void aDraftCitingAnUnconfirmedLineIsNotPrinted() throws Exception {
		AtomicReference<String> claimLine = new AtomicReference<>("none");
		when(ai.enabled()).thenReturn(true);
		when(ai.embeddingsEnabled()).thenReturn(false);
		when(ai.model()).thenReturn("test-model");
		when(ai.embeddingModel()).thenReturn("text-embedding-3-small");
		when(ai.structured(anyString(), anyString(), anyString(), any())).thenAnswer(invocation -> {
			String schema = invocation.getArgument(2);
			return json.readTree(switch (schema) {
				case "job_analysis" -> """
						{"requirements":[{"group":"required","text":"Kubernetes","quote":"Kubernetes"}]}
						""";
				case "evidence_map" -> """
						{"matches":[{"requirementId":"R1","support":"supported","explanation":"The project names it.","evidence":[{"sourceId":"%s","text":"Kubernetes"}]}]}
						""".formatted(claimLine.get());
				case "resume_draft" -> """
						{"bullets":[{"employer":"","title":"Pantry","dates":"","text":"Deployed on Kubernetes.","sourceIds":["%s"]}]}
						""".formatted(claimLine.get());
				case "draft_review" -> "{\"overlookedEvidence\":false,\"findings\":[]}";
				default -> "{\"title\":\"Platform Engineer\",\"company\":\"Contoso\",\"requirements\":[]}";
			});
		});
		MockHttpSession owner = register("tailor-unconfirmed-" + UUID.randomUUID() + "@example.com");
		mvc.perform(post("/api/v1/projects/import").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fileName\":\"README.md\",\"body\":\"# Pantry\\nDeployed on Kubernetes.\"}"))
			.andExpect(status().isCreated());
		for (SourceLine line : evidence.lines(userId(owner))) {
			if ("project".equals(line.kind()) && line.text().contains("Kubernetes")) {
				claimLine.set(line.id());
			}
		}
		assertThat(claimLine.get()).isNotEqualTo("none");
		MvcResult createdJob = mvc.perform(post("/api/v1/jobs").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(java.util.Map.of("body", "Platform Engineer at Contoso\nRequired: Kubernetes"))))
			.andExpect(status().isAccepted())
			.andReturn();
		String postingId = json.readTree(createdJob.getResponse().getContentAsString()).get("id").asString();
		MvcResult started = mvc.perform(post("/api/v1/jobs/" + postingId + "/tailor-runs").with(csrf()).session(owner))
			.andExpect(status().isAccepted())
			.andReturn();
		String runId = json.readTree(started.getResponse().getContentAsString()).get("id").asString();
		waitFor(owner, runId, "matched");
		mvc.perform(post("/api/v1/tailor-runs/" + runId + "/drafts").with(csrf()).session(owner))
			.andExpect(status().isAccepted());
		waitFor(owner, runId, "ready");
		mvc.perform(post("/api/v1/tailor-runs/" + runId + "/drafts/1/resume").with(csrf()).session(owner))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("not confirmed")));
		Integer aiVersions = jdbc.queryForObject(
				"select count(*) from tailored_resumes where posting_id = ? and origin = 'ai'", Integer.class,
				UUID.fromString(postingId));
		assertThat(aiVersions).isZero();
	}

	private static String nearestText(JsonNode run, String requirement) {
		for (JsonNode row : run.get("matches")) {
			if (row.get("text").asString().toLowerCase().contains(requirement.toLowerCase())) {
				return row.get("nearest").toString();
			}
		}
		return "";
	}

	private static float[] axis(String text) {
		float[] vector = new float[1536];
		String lower = text.toLowerCase();
		if (lower.contains("semantic search")) {
			vector[0] = 1f;
		}
		else if (lower.contains("design docs")) {
			vector[1] = 1f;
		}
		else if (lower.contains("elasticsearch")) {
			vector[2] = 1f;
		}
		else {
			vector[3 + Math.floorMod(lower.hashCode(), 1500)] = 1f;
		}
		return vector;
	}

	private JsonNode waitFor(MockHttpSession session, String runId, String status) throws Exception {
		for (int i = 0; i < 50; i++) {
			MvcResult result = mvc.perform(get("/api/v1/tailor-runs/" + runId).session(session)).andExpect(status().isOk()).andReturn();
			JsonNode body = json.readTree(result.getResponse().getContentAsString());
			if (status.equals(body.get("status").asString())) {
				return body;
			}
			if ("failed".equals(body.get("status").asString())) {
				throw new AssertionError(body.get("error").asString());
			}
			Thread.sleep(50);
		}
		throw new AssertionError("Run did not reach " + status);
	}

	private void waitForResume(MockHttpSession session, String postingId) throws Exception {
		for (int i = 0; i < 100; i++) {
			MvcResult result = mvc.perform(get("/api/v1/jobs/" + postingId + "/resumes").session(session))
				.andExpect(status().isOk())
				.andReturn();
			if (!json.readTree(result.getResponse().getContentAsString()).isEmpty()) {
				return;
			}
			Thread.sleep(50);
		}
		throw new AssertionError("The standard version was not built");
	}

	private UUID userId(MockHttpSession session) throws Exception {
		MvcResult me = mvc.perform(get("/api/v1/me").session(session)).andExpect(status().isOk()).andReturn();
		return UUID.fromString(json.readTree(me.getResponse().getContentAsString()).get("id").asString());
	}

	private MockHttpSession register(String email) throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/auth/register").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"password\":\"password1\"}"))
			.andExpect(status().isCreated())
			.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

	private static String analysis() {
		return """
				{"requirements":[
				  {"group":"required","text":"Build semantic search for the catalog","quote":"Build semantic search for the catalog"},
				  {"group":"required","text":"Elasticsearch experience","quote":"Elasticsearch experience"},
				  {"group":"required","text":"Python or Java","quote":"Python or Java"},
				  {"group":"preferred","text":"Write design docs for the team","quote":"Write design docs for the team"}
				]}
				""";
	}

	private static String matches(String searchId, String docsId) {
		return """
				{"matches":[
				  {"requirementId":"R1","support":"supported","explanation":"The catalog search line is the same work.","evidence":[{"sourceId":"%s","text":"semantic search"}]},
				  {"requirementId":"R2","support":"missing","explanation":"No line names Elasticsearch.","evidence":[]},
				  {"requirementId":"R3","support":"missing","explanation":"Neither language is in the record.","evidence":[]},
				  {"requirementId":"R4","support":"supported","explanation":"The design-doc line shows it.","evidence":[{"sourceId":"%s","text":"design docs"}]}
				]}
				""".formatted(searchId, docsId);
	}

	private static String firstDraft(String searchId) {
		return """
				{"bullets":[
				  {"employer":"Northwind","title":"Search Engineer","dates":"2020-01 to present","text":"Built a semantic search feature for the product catalog.","sourceIds":["%s"]},
				  {"employer":"Northwind","title":"Search Engineer","dates":"2020-01 to present","text":"Ran Elasticsearch clusters for the catalog.","sourceIds":["%s"]}
				]}
				""".formatted(searchId, searchId);
	}

	private static String revised(String searchId, String docsId) {
		return """
				{"bullets":[
				  {"employer":"Northwind","title":"Search Engineer","dates":"2020-01 to present","text":"Built a semantic search feature for the product catalog.","sourceIds":["%s"]},
				  {"employer":"Northwind","title":"Search Engineer","dates":"2020-01 to present","text":"Wrote design docs for the team before each release.","sourceIds":["%s"]}
				]}
				""".formatted(searchId, docsId);
	}

	private static String review(String docsId) {
		return """
				{"overlookedEvidence":false,"findings":[
				  {"kind":"unsupported","bulletId":"B2","requirementId":"R2","sourceIds":[],"correction":"Remove Elasticsearch. The cited line does not name it."},
				  {"kind":"omitted","bulletId":"","requirementId":"R4","sourceIds":["%s"],"correction":"Add the design-doc line. The record already supports it."}
				]}
				""".formatted(docsId);
	}

	private static String cleanReview() {
		return """
				{"overlookedEvidence":false,"findings":[]}
				""";
	}

}
