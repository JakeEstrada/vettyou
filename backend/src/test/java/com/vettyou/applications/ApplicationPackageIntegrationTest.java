package com.vettyou.applications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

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

import com.vettyou.jobs.JobReader;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "spring.profiles.active=test")
@AutoConfigureMockMvc
@Testcontainers
class ApplicationPackageIntegrationTest {

	private static final String NURSE_POSTING = """
			Registered Nurse at Harbor Hospital
			Required: Wound care on a medical unit
			Required: Medication administration
			Preferred: Electronic health record charting
			""";

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
			DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JsonMapper json;

	@MockitoBean
	private JobReader reader;

	@Test
	void packageKeepsTheThreeMeasuresApartZipsEveryFileAndRegeneratesWithoutTouchingTheSentVersion()
			throws Exception {
		when(reader.read(anyString())).thenAnswer(invocation -> {
			String body = invocation.getArgument(0);
			return body.contains("Registered Nurse")
					? new JobReader.Result("Registered Nurse", "Harbor Hospital", "rules",
							List.of(requirement("Wound care", "required", "Required: Wound care on a medical unit"),
									requirement("Medication administration", "required",
											"Required: Medication administration"),
									requirement("Electronic health record charting", "preferred",
											"Preferred: Electronic health record charting")),
							0)
					: new JobReader.Result("Pipe Welder", "Dock Works", "rules",
							List.of(requirement("TIG welding", "required", "Required: TIG welding on stainless pipe")),
							0);
		});
		MockHttpSession nurse = register("package-nurse-" + UUID.randomUUID() + "@example.com");
		MockHttpSession welder = register("package-welder-" + UUID.randomUUID() + "@example.com");
		experience(nurse, "County Clinic", "Registered Nurse",
				"Provided wound care on a medical unit.\\nCharted patient assessments in the electronic health record.");
		experience(welder, "Harbor Fabrication", "Pipe Welder", "Ran TIG welds on stainless pipe for the plant.");
		String letter = letter(nurse);
		String welderPosting = posting(welder, "Pipe Welder at Dock Works\nRequired: TIG welding on stainless pipe", "");
		String postingId = posting(nurse, NURSE_POSTING, "https://jobs.example.org/harbor/rn-77");

		JsonNode first = waitForVersions(nurse, postingId, 1);
		String v1 = first.get("versions").get(0).get("id").asString();
		assertThat(first.get("qualification").get("name").asString()).isEqualTo("Qualification match");
		assertThat(first.get("qualification").get("score").get("label").asString()).contains("Vettyou");
		assertThat(first.get("coverage").get("name").asString()).isEqualTo("Resume coverage");
		assertThat(first.get("coverage").get("origin").asString()).isEqualTo("standard");
		assertThat(first.get("coverage").get("version").asInt()).isEqualTo(1);
		assertThat(first.get("readability").get("total").asInt()).isPositive();
		assertThat(first.get("readability").get("passed").asInt())
			.isLessThanOrEqualTo(first.get("readability").get("total").asInt());
		assertThat(first.get("source").get("sourceUrl").asString()).isEqualTo("https://jobs.example.org/harbor/rn-77");
		assertThat(first.get("application").get("status").asString()).isEqualTo("draft");
		assertThat(first.get("note").asString()).contains("not before-and-after", "employer's ATS score");
		assertThat(first.get("aiAvailable").asBoolean()).isFalse();
		assertThat(first.get("missing").toString()).containsIgnoringCase("medication");
		assertThat(first.get("documents")).hasSize(6);
		String applicationId = first.get("application").get("id").asString();

		mvc.perform(get("/api/v1/jobs/" + postingId + "/package").session(welder)).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/jobs/" + postingId + "/package.zip").session(welder))
			.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/jobs/" + postingId + "/package/missing.md").session(welder))
			.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/jobs/" + postingId + "/resumes/" + v1 + "/evidence").session(welder))
			.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/jobs/" + welderPosting + "/package").param("resume", v1).session(welder))
			.andExpect(status().isNotFound());

		Map<String, byte[]> files = unzip(mvc.perform(get("/api/v1/jobs/" + postingId + "/package.zip").session(nurse))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsByteArray());
		assertThat(files.keySet()).containsExactly("Resume.pdf", "Job.md", "Job_Original.md",
				"Compatibility_Report.pdf", "Missing_Qualifications.md", "SHA256SUMS.txt");
		assertThat(new String(files.get("Resume.pdf"), 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
		assertThat(new String(files.get("Compatibility_Report.pdf"), 0, 4, StandardCharsets.US_ASCII))
			.isEqualTo("%PDF");
		String original = mvc.perform(get("/api/v1/jobs/" + postingId + "/posting.md").session(nurse))
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);
		assertThat(utf8(files.get("Job_Original.md"))).isEqualTo(original);
		assertThat(utf8(files.get("Job.md"))).contains("https://jobs.example.org/harbor/rn-77");
		assertThat(utf8(files.get("Missing_Qualifications.md"))).containsIgnoringCase("medication")
			.contains("Vettyou estimate");
		String sums = utf8(files.get("SHA256SUMS.txt"));
		for (Map.Entry<String, byte[]> file : files.entrySet()) {
			if (!file.getKey().equals("SHA256SUMS.txt")) {
				assertThat(sums).contains(sha256(file.getValue()) + "  " + file.getKey());
			}
		}

		MvcResult shown = mvc.perform(get("/api/v1/jobs/" + postingId + "/resumes/" + v1 + "/evidence").session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.origin").value("standard"))
			.andExpect(jsonPath("$.note").isNotEmpty())
			.andReturn();
		JsonNode trail = json.readTree(shown.getResponse().getContentAsString());
		assertThat(trail.get("printed")).isNotEmpty();
		for (JsonNode bullet : trail.get("printed")) {
			JsonNode proof = bullet.get("sources").get(0);
			assertThat(proof.get("status").asString()).isEqualTo("confirmed");
			assertThat(proof.get("sourceVersion").asString()).startsWith("Job write-up version 1");
			assertThat(original).doesNotContain(proof.get("quote").asString());
		}

		mvc.perform(post("/api/v1/applications").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Registered Nurse","company":"Harbor Hospital","location":"","pay":"","status":"draft","postingId":"%s","notes":""}
					""".formatted(postingId)))
			.andExpect(status().isConflict());
		MvcResult applied = mvc.perform(put("/api/v1/applications/" + applicationId).with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Registered Nurse","company":"Harbor Hospital","location":"","pay":"","status":"applied","postingId":"%s","appliedAt":"2026-12-14T16:00:00Z","notes":"","coverLetterId":"%s"}
					""".formatted(postingId, letter)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sentResumeVersion").value(1))
			.andExpect(jsonPath("$.coverLetterId").value(letter))
			.andReturn();
		int sentScore = json.readTree(applied.getResponse().getContentAsString()).get("estimate").asInt();

		MvcResult opened = mvc.perform(post("/api/v1/jobs/" + postingId + "/interview").with(csrf()).session(nurse))
			.andExpect(status().isOk())
			.andReturn();
		String medication = null;
		for (JsonNode question : json.readTree(opened.getResponse().getContentAsString())) {
			if (question.get("requirementText").asString().toLowerCase().contains("medication")) {
				medication = question.get("id").asString();
			}
		}
		assertThat(medication).isNotNull();
		MvcResult answered = mvc
			.perform(post("/api/v1/jobs/" + postingId + "/interview/" + medication + "/answers").with(csrf())
				.session(nurse)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"setting":"professional","originalText":"I gave scheduled medication administration on a medical unit."}
						"""))
			.andExpect(status().isOk())
			.andReturn();
		String entry = json.readTree(answered.getResponse().getContentAsString()).get("knowledgeEntryId").asString();
		mvc.perform(get("/api/v1/jobs/" + postingId + "/package").session(nurse))
			.andExpect(jsonPath("$.interview.waiting").value(1))
			.andExpect(jsonPath("$.canRegenerate").value(false));
		mvc.perform(post("/api/v1/knowledge/" + entry + "/decision").with(csrf())
			.session(nurse)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"decision\":\"approved\"}"))
			.andExpect(status().isOk());
		mvc.perform(get("/api/v1/jobs/" + postingId + "/package").session(nurse))
			.andExpect(jsonPath("$.interview.approved").value(1))
			.andExpect(jsonPath("$.evidenceChanged").value(true))
			.andExpect(jsonPath("$.canRegenerate").value(true));

		mvc.perform(post("/api/v1/jobs/" + postingId + "/match").with(csrf()).session(nurse))
			.andExpect(status().isAccepted());
		waitForStatus(nurse, postingId, "ready");
		mvc.perform(post("/api/v1/jobs/" + postingId + "/resumes").with(csrf()).session(nurse))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.version").value(2))
			.andExpect(jsonPath("$.plainText", containsString("wound care")));

		JsonNode after = packageOf(nurse, postingId, "");
		assertThat(after.get("qualification").get("total").asInt())
			.isGreaterThan(first.get("qualification").get("total").asInt());
		assertThat(after.get("missing").toString()).doesNotContainIgnoringCase("medication");
		assertThat(after.get("selectedResumeId").asString()).isEqualTo(v1);
		assertThat(after.get("versions")).hasSize(2);
		assertThat(after.get("versions").get(1).get("sent").asBoolean()).isTrue();
		assertThat(after.get("application").get("sentResumeVersion").asInt()).isEqualTo(1);
		assertThat(after.get("application").get("sentScore").asInt()).isEqualTo(sentScore);
		assertThat(after.get("canRegenerate").asBoolean()).isFalse();
		String v2 = after.get("versions").get(0).get("id").asString();
		JsonNode latest = packageOf(nurse, postingId, v2);
		assertThat(latest.get("coverage").get("version").asInt()).isEqualTo(2);
		assertThat(latest.get("qualification").get("total").asInt())
			.isEqualTo(after.get("qualification").get("total").asInt());
		Map<String, byte[]> sent = unzip(mvc.perform(get("/api/v1/jobs/" + postingId + "/package.zip").session(nurse))
			.andReturn()
			.getResponse()
			.getContentAsByteArray());
		assertThat(sent.get("Resume.pdf")).isEqualTo(files.get("Resume.pdf"));
		assertThat(utf8(sent.get("Cover_Letter.md"))).contains("I am writing about the nurse role.");
		assertThat(after.get("coverLetter").get("id").asString()).isEqualTo(letter);
		mvc.perform(get("/api/v1/jobs/" + welderPosting + "/package").session(welder))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.coverLetter").doesNotExist());
	}

	private JsonNode waitForVersions(MockHttpSession session, String postingId, int count) throws Exception {
		for (int i = 0; i < 100; i++) {
			JsonNode body = packageOf(session, postingId, "");
			if ("failed".equals(body.get("status").asString())) {
				throw new AssertionError(body.get("error").asString());
			}
			if (body.get("versions").size() >= count) {
				return body;
			}
			Thread.sleep(50);
		}
		throw new AssertionError("No resume version was built");
	}

	private void waitForStatus(MockHttpSession session, String postingId, String wanted) throws Exception {
		for (int i = 0; i < 100; i++) {
			MvcResult result = mvc.perform(get("/api/v1/jobs/" + postingId).session(session)).andReturn();
			if (wanted.equals(json.readTree(result.getResponse().getContentAsString()).get("status").asString())) {
				return;
			}
			Thread.sleep(50);
		}
		throw new AssertionError("Posting did not reach " + wanted);
	}

	private JsonNode packageOf(MockHttpSession session, String postingId, String resume) throws Exception {
		var request = get("/api/v1/jobs/" + postingId + "/package").session(session);
		if (!resume.isEmpty()) {
			request = request.param("resume", resume);
		}
		MvcResult result = mvc.perform(request).andExpect(status().isOk()).andReturn();
		return json.readTree(result.getResponse().getContentAsString());
	}

	private void experience(MockHttpSession session, String employer, String title, String body) throws Exception {
		mvc.perform(post("/api/v1/experiences").with(csrf())
			.session(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"employer":"%s","title":"%s","location":"","startDate":"2020-01-01","endDate":null,"current":true,"body":"%s"}
					""".formatted(employer, title, body)))
			.andExpect(status().isCreated());
	}

	private String posting(MockHttpSession session, String body, String sourceUrl) throws Exception {
		MvcResult created = mvc.perform(post("/api/v1/jobs").with(csrf())
			.session(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("body", body, "sourceUrl", sourceUrl))))
			.andExpect(status().isAccepted())
			.andReturn();
		return json.readTree(created.getResponse().getContentAsString()).get("id").asString();
	}

	private String letter(MockHttpSession session) throws Exception {
		MvcResult created = mvc.perform(post("/api/v1/knowledge").with(csrf())
			.session(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"sourceType":"cover_letter","employer":"Harbor Hospital","title":"Letter","originalText":"I am writing about the nurse role.","technologies":"","setting":"professional"}
					"""))
			.andExpect(status().isCreated())
			.andReturn();
		String id = json.readTree(created.getResponse().getContentAsString()).get("id").asString();
		mvc.perform(post("/api/v1/knowledge/" + id + "/decision").with(csrf())
			.session(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"decision\":\"approved\"}"))
			.andExpect(status().isOk());
		return id;
	}

	private MockHttpSession register(String email) throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/auth/register").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"password\":\"password1\"}"))
			.andExpect(status().isCreated())
			.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

	private static JobReader.Requirement requirement(String skill, String importance, String quote) {
		return new JobReader.Requirement(skill, "qualification", importance, "practice", quote, "all",
				List.of(new JobReader.Part(skill, skill.toLowerCase())));
	}

	private static Map<String, byte[]> unzip(byte[] bytes) throws Exception {
		Map<String, byte[]> files = new LinkedHashMap<>();
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				files.put(entry.getName(), zip.readAllBytes());
			}
		}
		return files;
	}

	private static String utf8(byte[] bytes) {
		return new String(bytes, StandardCharsets.UTF_8);
	}

	private static String sha256(byte[] bytes) throws Exception {
		return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
	}

}
