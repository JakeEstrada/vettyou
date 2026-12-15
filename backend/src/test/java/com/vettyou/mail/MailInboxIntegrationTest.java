package com.vettyou.mail;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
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

import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "spring.profiles.active=test")
@AutoConfigureMockMvc
@Testcontainers
class MailInboxIntegrationTest {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JsonMapper json;

	@MockitoBean
	private ImapGateway imap;

	@Test
	void syncClassifiesMailAndDoesNotChangeStatusUntilConfirmed() throws Exception {
		MockHttpSession owner = register("owner-" + UUID.randomUUID() + "@example.com");
		MockHttpSession other = register("other-" + UUID.randomUUID() + "@example.com");
		connect(owner);
		when(imap.fetch(anyString(), anyInt(), anyString(), anyString(), eq("INBOX"), anyLong(), anyLong(), anyInt()))
			.thenReturn(new ImapFetch(7, 11, List.of(
					new ImapMessage(10, "<thanks@hoag>", "jobs@hoag.org", "Hoag Recruiting", "Thank you for applying",
							Instant.parse("2026-01-02T00:00:00Z"), "We received your application for Registered Nurse."),
					new ImapMessage(11, "<no@ensign>", "noreply@ensignservices.com", "Ensign Talent",
							"Your application update", Instant.parse("2026-01-03T00:00:00Z"),
							"Unfortunately we chose another candidate for this role."))));
		when(imap.fetch(anyString(), anyInt(), anyString(), anyString(), eq("Sent"), anyLong(), anyLong(), anyInt()))
			.thenReturn(ImapFetch.empty());
		when(imap.fetch(anyString(), anyInt(), anyString(), anyString(), eq("INBOX.Sent"), anyLong(), anyLong(), anyInt()))
			.thenReturn(ImapFetch.empty());

		mvc.perform(post("/api/v1/applications").with(csrf())
			.session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"title":"Registered Nurse","company":"Hoag Hospital","status":"draft"}
					"""))
			.andExpect(status().isCreated());

		MvcResult synced = mvc.perform(post("/api/v1/mail/sync").with(csrf()).session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.fetched").value(2))
			.andExpect(jsonPath("$.pending").value(2))
			.andExpect(jsonPath("$.messages[0].category").value("rejected"))
			.andExpect(jsonPath("$.messages[1].category").value("applied"))
			.andExpect(jsonPath("$.messages[1].proposedCompany").value("Hoag Hospital"))
			.andExpect(jsonPath("$.messages[0].folder").value("INBOX"))
			.andExpect(jsonPath("$.messages[0].section").value("other"))
			.andExpect(content().string(not(containsString("app-pass-1"))))
			.andReturn();
		String thanksId = json.readTree(synced.getResponse().getContentAsString()).get("messages").get(1).get("id")
			.asString();
		String rejectedId = json.readTree(synced.getResponse().getContentAsString()).get("messages").get(0).get("id")
			.asString();

		mvc.perform(get("/api/v1/applications").session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].status").value("draft"));

		mvc.perform(get("/api/v1/mail/messages").session(other))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));
		mvc.perform(post("/api/v1/mail/messages/" + thanksId + "/accept").with(csrf()).session(other))
			.andExpect(status().isNotFound());

		mvc.perform(post("/api/v1/mail/messages/" + thanksId + "/accept").with(csrf()).session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("applied"))
			.andExpect(jsonPath("$.company").value("Hoag Hospital"));

		mvc.perform(post("/api/v1/mail/messages/" + rejectedId + "/accept").with(csrf()).session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("rejected"))
			.andExpect(jsonPath("$.company").value("Ensign Talent"));

		mvc.perform(get("/api/v1/mail/messages").session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));
		mvc.perform(get("/api/v1/applications").session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(2));
	}

	@Test
	void usesMailboxFoldersAndSkipsJobListingAds() throws Exception {
		MockHttpSession owner = register("folders-" + UUID.randomUUID() + "@example.com");
		connect(owner);
		when(imap.listFolders(anyString(), anyInt(), anyString(), anyString())).thenReturn(List.of("INBOX",
				"INBOX.Applications Recieved", "INBOX.Rejections", "INBOX.WINS", "INBOX.Job Listings",
				"INBOX.Job Listings.Indeed", "INBOX.Job Listings.Glassdoor Jobs", "INBOX.Job Listings.Monster"));
		when(imap.fetch(anyString(), anyInt(), anyString(), anyString(), anyString(), anyLong(), anyLong(), anyInt()))
			.thenReturn(ImapFetch.empty());
		when(imap.fetch(anyString(), anyInt(), anyString(), anyString(), eq("INBOX.Applications Recieved"), anyLong(),
				anyLong(), anyInt()))
			.thenReturn(new ImapFetch(3, 4, List.of(new ImapMessage(4, "<thanks@hoag>", "jobs@hoag.org", "Hoag Recruiting",
					"Thank you for applying", Instant.parse("2026-01-02T00:00:00Z"),
					"We received your application for Registered Nurse."))));
		when(imap.fetch(anyString(), anyInt(), anyString(), anyString(), eq("INBOX.Rejections"), anyLong(), anyLong(),
				anyInt()))
			.thenReturn(new ImapFetch(5, 6, List.of(new ImapMessage(6, "<no@ensign>", "noreply@ensignservices.com",
					"Ensign Talent", "Your application update", Instant.parse("2026-01-03T00:00:00Z"),
					"Unfortunately we chose another candidate for this role."))));
		when(imap.fetch(anyString(), anyInt(), anyString(), anyString(), eq("INBOX.Job Listings"), anyLong(), anyLong(),
				anyInt()))
			.thenReturn(new ImapFetch(9, 12, List.of(new ImapMessage(12, "<jobs@honeywell>", "noreply@honeywell.com",
					"Human Resources", "New job opportunities at Honeywell", Instant.parse("2026-01-04T00:00:00Z"),
					"We have new jobs that might interest you."))));

		mvc.perform(post("/api/v1/mail/sync").with(csrf()).session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.fetched").value(2))
			.andExpect(jsonPath("$.pending").value(2))
			.andExpect(jsonPath("$.messages[0].section").value("rejections"))
			.andExpect(jsonPath("$.messages[0].folder").value("INBOX.Rejections"))
			.andExpect(jsonPath("$.messages[1].section").value("received"))
			.andExpect(jsonPath("$.messages[1].folder").value("INBOX.Applications Recieved"))
			.andExpect(content().string(not(containsString("Honeywell"))));

		verify(imap, never()).fetch(anyString(), anyInt(), anyString(), anyString(), eq("INBOX.Job Listings"), anyLong(),
				anyLong(), anyInt());
		verify(imap, never()).fetch(anyString(), anyInt(), anyString(), anyString(), eq("INBOX.Job Listings.Indeed"),
				anyLong(), anyLong(), anyInt());
	}

	@Test
	void anAssessmentStaysOffTheApplicationUntilTheLabelIsCorrected() throws Exception {
		MockHttpSession owner = register("assess-" + UUID.randomUUID() + "@example.com");
		MockHttpSession other = register("assess-other-" + UUID.randomUUID() + "@example.com");
		connect(owner);
		when(imap.fetch(anyString(), anyInt(), anyString(), anyString(), eq("INBOX"), anyLong(), anyLong(), anyInt()))
			.thenReturn(new ImapFetch(3, 4, List.of(new ImapMessage(4, "<assess@clinic>", "jobs@clinic.example",
					"County Clinic", "Next step", Instant.parse("2026-02-01T00:00:00Z"),
					"Please complete the assessment for the nurse role."))));
		when(imap.fetch(anyString(), anyInt(), anyString(), anyString(), eq("Sent"), anyLong(), anyLong(), anyInt()))
			.thenReturn(ImapFetch.empty());
		when(imap.fetch(anyString(), anyInt(), anyString(), anyString(), eq("INBOX.Sent"), anyLong(), anyLong(), anyInt()))
			.thenReturn(ImapFetch.empty());

		MvcResult synced = mvc.perform(post("/api/v1/mail/sync").with(csrf()).session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.messages[0].category").value("assessment"))
			.andExpect(jsonPath("$.messages[0].confidence").value("high"))
			.andReturn();
		String id = json.readTree(synced.getResponse().getContentAsString()).get("messages").get(0).get("id").asString();

		mvc.perform(post("/api/v1/mail/messages/" + id + "/accept").with(csrf()).session(owner))
			.andExpect(status().isUnprocessableEntity());
		mvc.perform(put("/api/v1/mail/messages/" + id + "/category").with(csrf()).session(other)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"category\":\"interview\"}"))
			.andExpect(status().isNotFound());
		mvc.perform(put("/api/v1/mail/messages/" + id + "/category").with(csrf()).session(owner)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"category\":\"interview\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.category").value("interview"))
			.andExpect(jsonPath("$.confidence").value("corrected"));
		mvc.perform(post("/api/v1/mail/messages/" + id + "/accept").with(csrf()).session(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("interview"));
	}

	@Test
	void eachJobCardShowsOnlyItsOwnersConfirmedAndWaitingMail() throws Exception {
		MockHttpSession nurse = register("card-nurse-" + UUID.randomUUID() + "@example.com");
		MockHttpSession welder = register("card-welder-" + UUID.randomUUID() + "@example.com");
		connect(nurse);
		when(imap.fetch(anyString(), anyInt(), anyString(), anyString(), anyString(), anyLong(), anyLong(), anyInt()))
			.thenReturn(ImapFetch.empty());
		when(imap.fetch(anyString(), anyInt(), anyString(), anyString(), eq("INBOX"), anyLong(), anyLong(), anyInt()))
			.thenReturn(new ImapFetch(4, 21, List.of(
					new ImapMessage(20, "<thanks@hoag>", "jobs@hoag.org", "Hoag Recruiting", "Thank you for applying",
							Instant.parse("2026-02-02T00:00:00Z"), "We received your application for Charge Nurse."),
					new ImapMessage(21, "<screen@hoag>", "recruiter@hoag.org", "Hoag Recruiting", "Next steps",
							Instant.parse("2026-02-09T00:00:00Z"),
							"We would like to schedule a phone screen for Charge Nurse."))));

		String nurseJob = created(nurse, """
				{"title":"Charge Nurse","company":"Hoag Hospital","status":"draft"}
				""");
		String welderJob = created(welder, """
				{"title":"Pipe Welder","company":"Gulf Fabrication","status":"draft"}
				""");

		MvcResult synced = mvc.perform(post("/api/v1/mail/sync").with(csrf()).session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pending").value(2))
			.andExpect(jsonPath("$.messages[1].category").value("applied"))
			.andExpect(jsonPath("$.messages[1].proposedApplicationId").value(nurseJob))
			.andExpect(jsonPath("$.messages[0].proposedApplicationId").value(nurseJob))
			.andReturn();
		String thanksId = json.readTree(synced.getResponse().getContentAsString()).get("messages").get(1).get("id")
			.asString();

		mvc.perform(get("/api/v1/applications/" + nurseJob + "/mail").session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.confirmed.length()").value(0))
			.andExpect(jsonPath("$.waiting.length()").value(2));

		mvc.perform(post("/api/v1/mail/messages/" + thanksId + "/accept").with(csrf()).session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("applied"));

		mvc.perform(get("/api/v1/applications/" + nurseJob + "/mail").session(nurse))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.confirmed.length()").value(1))
			.andExpect(jsonPath("$.confirmed[0].id").value(thanksId))
			.andExpect(jsonPath("$.confirmed[0].category").value("applied"))
			.andExpect(jsonPath("$.confirmed[0].reviewState").value("accepted"))
			.andExpect(jsonPath("$.waiting.length()").value(1))
			.andExpect(jsonPath("$.waiting[0].category").value("interview"))
			.andExpect(content().string(not(containsString("app-pass-1"))));

		mvc.perform(get("/api/v1/applications/" + nurseJob + "/mail").session(welder))
			.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/applications/" + welderJob + "/mail").session(welder))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.confirmed.length()").value(0))
			.andExpect(jsonPath("$.waiting.length()").value(0))
			.andExpect(content().string(not(containsString("Hoag"))));
		mvc.perform(get("/api/v1/applications/" + welderJob + "/mail").session(nurse))
			.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/applications/" + UUID.randomUUID() + "/mail").session(nurse))
			.andExpect(status().isNotFound());
	}

	private String created(MockHttpSession session, String body) throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/applications").with(csrf())
			.session(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body))
			.andExpect(status().isCreated())
			.andReturn();
		return json.readTree(result.getResponse().getContentAsString()).get("id").asString();
	}

	private void connect(MockHttpSession session) throws Exception {
		mvc.perform(post("/api/v1/mail/connections").with(csrf())
			.session(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"email":"inbox@example.com","password":"app-pass-1"}
					"""))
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
