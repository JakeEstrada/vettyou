package com.vettyou.jobs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.InetAddress;
import java.net.URI;
import java.util.List;
import java.util.UUID;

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
import com.vettyou.jobs.JobUrlPolicy.NameResolver;

import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "spring.profiles.active=test")
@AutoConfigureMockMvc
@Testcontainers
class JobUrlIntegrationTest {

	private static final String NURSE = """
			{"title":"Registered Nurse","location":{"name":"Seaside, OR"},
			 "content":"<p>Provide wound care on a medical unit for the county clinic.</p><p>Current RN license required.</p>"}
			""";

	private static final String NURSE_CHANGED = """
			{"title":"Registered Nurse","location":{"name":"Seaside, OR"},
			 "content":"<p>Provide wound care on a medical unit for the county clinic.</p><p>Current RN license and a BLS card are required.</p>"}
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
	private OpenAiClient ai;

	@MockitoBean
	private JobPageClient pages;

	@MockitoBean
	private NameResolver names;

	@Test
	void importsAPermittedUrlOnceAndKeepsThePreviousVersionWhenItChanges() throws Exception {
		when(names.resolve(any())).thenReturn(List.of(InetAddress.getByAddress(new byte[] { 1, 1, 1, 1 })));
		when(ai.enabled()).thenReturn(false);
		when(pages.get(any())).thenReturn(page(NURSE));
		MockHttpSession owner = register("nurse-" + UUID.randomUUID() + "@example.com");
		MockHttpSession other = register("welder-" + UUID.randomUUID() + "@example.com");

		mvc.perform(post("/api/v1/jobs/from-url").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"url\":\"https://127.0.0.1/jobs/1\"}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.fieldErrors[0].field").value("url"));
		mvc.perform(post("/api/v1/jobs/from-url").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"url\":\"https://www.linkedin.com/jobs/view/55\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.outcome").value("paste_required"))
			.andExpect(jsonPath("$.provider").value("linkedin"))
			.andExpect(jsonPath("$.canonicalUrl").value("https://www.linkedin.com/jobs/view/55"));

		MvcResult created = mvc.perform(post("/api/v1/jobs/from-url").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"url\":\"https://boards.greenhouse.io/county/jobs/401?utm_source=li\"}"))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.outcome").value("reading"))
			.andExpect(jsonPath("$.duplicate").value(false))
			.andExpect(jsonPath("$.postingVersion").value(1))
			.andExpect(jsonPath("$.provider").value("greenhouse"))
			.andReturn();
		String id = json.readTree(created.getResponse().getContentAsString()).path("posting").path("id").asString();

		mvc.perform(post("/api/v1/jobs/from-url").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"url\":\"https://boards.greenhouse.io/county/jobs/401\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.outcome").value("duplicate"))
			.andExpect(jsonPath("$.posting.id").value(id));
		verify(pages, times(2)).get(any());

		mvc.perform(get("/api/v1/jobs/" + id + "/posting.md").session(owner))
			.andExpect(status().isOk());
		String stored = mvc.perform(get("/api/v1/jobs/" + id + "/posting.md").session(owner))
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertThat(stored).contains("Provide wound care").doesNotContain("<p>");
		String structured = mvc.perform(get("/api/v1/jobs/" + id + "/structured.md").session(owner))
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertThat(structured).contains("https://boards.greenhouse.io/county/jobs/401", "Registered Nurse")
			.doesNotContain("Compensation");

		mvc.perform(get("/api/v1/applications").session(owner))
			.andExpect(jsonPath("$[0].postingId").value(id))
			.andExpect(jsonPath("$[0].status").value("draft"));
		mvc.perform(get("/api/v1/jobs/" + id).session(other)).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/jobs/" + id + "/structured.md").session(other)).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/applications").session(other)).andExpect(jsonPath("$", hasSize(0)));

		when(pages.get(any())).thenReturn(page(NURSE_CHANGED));
		MvcResult next = mvc.perform(post("/api/v1/jobs/from-url").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"url\":\"https://boards.greenhouse.io/county/jobs/401\"}"))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.postingVersion").value(2))
			.andReturn();
		String second = json.readTree(next.getResponse().getContentAsString()).path("posting").path("id").asString();
		assertThat(second).isNotEqualTo(id);
		assertThat(mvc.perform(get("/api/v1/jobs/" + id + "/posting.md").session(owner))
			.andReturn()
			.getResponse()
			.getContentAsString()).isEqualTo(stored);
		assertThat(mvc.perform(get("/api/v1/jobs/" + second + "/posting.md").session(owner))
			.andReturn()
			.getResponse()
			.getContentAsString()).contains("BLS card");
		mvc.perform(get("/api/v1/applications").session(owner)).andExpect(jsonPath("$", hasSize(2)));

		mvc.perform(post("/api/v1/jobs/from-url").with(csrf())
			.session(other)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"url\":\"https://boards.greenhouse.io/county/jobs/401\"}"))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.posting.id", not(id)));
		mvc.perform(get("/api/v1/jobs").session(owner)).andExpect(jsonPath("$", hasSize(2)));
	}

	private static JobPageClient.FetchedPage page(String body) {
		return new JobPageClient.FetchedPage(200,
				URI.create("https://boards-api.greenhouse.io/v1/boards/county/jobs/401?content=true"), "application/json",
				body);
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
