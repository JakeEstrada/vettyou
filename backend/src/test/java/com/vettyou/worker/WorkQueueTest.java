package com.vettyou.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

@SpringBootTest(properties = "spring.profiles.active=test")
@AutoConfigureMockMvc
@Testcontainers
class WorkQueueTest {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
			DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private WorkQueue queue;

	@Autowired
	private ProcessRole process;

	@Test
	void claimIsExclusiveAndAnotherAccountCannotSeeTheRow() throws Exception {
		assertThat(process.role()).isEqualTo("all");
		String nurseEmail = "nurse-queue-" + UUID.randomUUID() + "@example.com";
		String welderEmail = "welder-queue-" + UUID.randomUUID() + "@example.com";
		register(nurseEmail);
		register(welderEmail);
		UUID nurseId = jdbc.queryForObject("select id from users where email = ?", UUID.class, nurseEmail);
		UUID welderId = jdbc.queryForObject("select id from users where email = ?", UUID.class, welderEmail);

		UUID first = queue.enqueue(nurseId, "job-read", "nurse-posting", "job-read:nurse", 1);
		UUID again = queue.enqueue(nurseId, "job-read", "nurse-posting", "job-read:nurse", 1);
		queue.enqueue(welderId, "job-read", "welder-posting", "job-read:welder", 3);
		assertThat(again).isEqualTo(first);
		assertThat(queue.forUser(welderId)).extracting(WorkItem::payload).containsExactly("welder-posting");
		assertThat(queue.forUser(nurseId)).extracting(WorkItem::payload).containsExactly("nurse-posting");

		WorkItem claimed = queue.claim("worker-a").orElseThrow();
		WorkItem second = queue.claim("worker-b").orElseThrow();
		assertThat(claimed.payload()).isNotEqualTo(second.payload());
		assertThat(queue.claim("worker-c")).isEmpty();

		queue.fail(claimed.id(), "boom");
		assertThat(queue.forUser(claimed.userId()).get(0).status()).isEqualTo("dead");
		queue.complete(second.id());
		assertThat(queue.forUser(second.userId()).get(0).status()).isEqualTo("done");
	}

	@Test
	void resumeRoleLeavesTheOtherAccountsDocumentQueuedUntilItsLeaseExpires() throws Exception {
		String nurseEmail = "nurse-role-" + UUID.randomUUID() + "@example.com";
		String welderEmail = "welder-role-" + UUID.randomUUID() + "@example.com";
		register(nurseEmail);
		register(welderEmail);
		UUID nurseId = jdbc.queryForObject("select id from users where email = ?", UUID.class, nurseEmail);
		UUID welderId = jdbc.queryForObject("select id from users where email = ?", UUID.class, welderEmail);

		queue.enqueue(nurseId, WorkKinds.JOB_READ, "nurse-doc", "doc:" + nurseId, 3);
		queue.enqueue(welderId, WorkKinds.TAILOR_MATCH, "welder-resume", "resume:" + welderId, 3);
		queue.enqueue(welderId, WorkKinds.JOB_READ, "one-try", "one-try:" + welderId, 1);

		WorkItem resume = queue.claim("resume-pod", WorkKinds.RESUME).orElseThrow();
		assertThat(resume.userId()).isEqualTo(welderId);
		assertThat(resume.payload()).isEqualTo("welder-resume");
		assertThat(queue.forUser(nurseId)).extracting(WorkItem::payload).containsExactly("nurse-doc");
		assertThat(queue.claim("resume-pod-2", WorkKinds.RESUME)).isEmpty();

		jdbc.update("update work_items set locked_until = now() - interval '1 minute' where id = ?", resume.id());
		WorkItem again = queue.claim("resume-pod-3", WorkKinds.RESUME).orElseThrow();
		assertThat(again.id()).isEqualTo(resume.id());
		assertThat(again.attempts()).isEqualTo(2);

		WorkItem document = queue.claim("doc-pod", WorkKinds.DOCUMENTS).orElseThrow();
		assertThat(document.payload()).isEqualTo("nurse-doc");
		WorkItem once = queue.claim("doc-pod-2", WorkKinds.DOCUMENTS).orElseThrow();
		assertThat(once.payload()).isEqualTo("one-try");
		jdbc.update("update work_items set locked_until = now() - interval '1 minute' where id = ?", once.id());
		assertThat(queue.claim("doc-pod-3", WorkKinds.DOCUMENTS)).isEmpty();
		assertThat(queue.forUser(welderId).stream().filter(item -> item.id().equals(once.id())).findFirst().orElseThrow()
			.status()).isEqualTo("dead");
	}

	private void register(String email) throws Exception {
		mvc.perform(post("/api/v1/auth/register").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"password\":\"password1\"}"))
			.andExpect(status().isCreated());
	}

}
