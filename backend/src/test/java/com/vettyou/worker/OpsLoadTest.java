package com.vettyou.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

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

@SpringBootTest(properties = { "spring.profiles.active=test", "vettyou.ops.viewers=capacity-nurse@example.com",
		"vettyou.ai.max-in-flight=1" })
@AutoConfigureMockMvc
@Testcontainers
class OpsLoadTest {

	private static final String MOCK_MODEL = "{\"ok\":true,\"note\":\"synthetic-model-reply\"}";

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
	private ProviderPermit permits;

	@Autowired
	private ProcessSampler sampler;

	@Autowired
	private OpsService ops;

	@Test
	void syntheticJobsStayInsideOnePermitAndOffTheOtherAccount() throws Exception {
		MockHttpSession nurse = register("capacity-nurse@example.com");
		String welderEmail = "capacity-welder-" + UUID.randomUUID() + "@example.com";
		MockHttpSession welder = register(welderEmail);
		UUID nurseId = jdbc.queryForObject("select id from users where email = ?", UUID.class,
				"capacity-nurse@example.com");
		UUID welderId = jdbc.queryForObject("select id from users where email = ?", UUID.class, welderEmail);

		List<String> secrets = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			String secret = "clinic-note-" + i;
			secrets.add(secret);
			UUID first = queue.enqueue(nurseId, WorkKinds.JOB_READ, secret, "load-nurse-" + i, 3);
			UUID again = queue.enqueue(nurseId, WorkKinds.JOB_READ, secret, "load-nurse-" + i, 3);
			assertThat(again).isEqualTo(first);
		}
		for (int i = 0; i < 4; i++) {
			String secret = "weld-note-" + i;
			secrets.add(secret);
			queue.enqueue(welderId, WorkKinds.JOB_READ, secret, "load-welder-" + i, 3);
		}

		sampler.sample();
		String body = mvc.perform(get("/api/v1/ops").session(nurse)).andExpect(status().isOk()).andReturn()
			.getResponse()
			.getContentAsString();
		assertThat(body).contains("\"queued\":12");
		for (String secret : secrets) {
			assertThat(body).doesNotContain(secret);
		}
		assertThat(body).doesNotContain(MOCK_MODEL);
		assertThat(body).contains("guideline");
		mvc.perform(get("/api/v1/ops").session(welder)).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/ops")).andExpect(status().isUnauthorized());

		WorkItem held = queue.claim("load-a").orElseThrow();
		UUID same = queue.enqueue(held.userId(), held.kind(), held.payload(), "load-nurse-0", 3);
		assertThat(same).isEqualTo(held.id());
		assertThat(jdbc.queryForObject("select attempts from work_items where id = ?", Integer.class, held.id()))
			.isEqualTo(1);
		queue.complete(held.id());

		AtomicInteger inModel = new AtomicInteger();
		AtomicInteger peak = new AtomicInteger();
		ExecutorService pool = Executors.newFixedThreadPool(4);
		List<Future<?>> runs = new ArrayList<>();
		for (int n = 0; n < 4; n++) {
			runs.add(pool.submit(() -> drain(inModel, peak)));
		}
		for (Future<?> run : runs) {
			run.get();
		}
		pool.shutdown();

		assertThat(peak.get()).isEqualTo(1);
		assertThat(queue.claim("load-left")).isEmpty();
		OpsSnapshot after = ops.snapshot();
		assertThat(after.queue().queued()).isZero();
		assertThat(after.queue().p50Ms()).isNotNull();
		assertThat(after.queue().doneLastHour()).isGreaterThanOrEqualTo(12);
		assertThat(queue.forUser(welderId)).allMatch(item -> item.payload().startsWith("weld-note"));
		assertThat(queue.forUser(nurseId)).noneMatch(item -> item.payload().startsWith("weld-note"));
	}

	private void drain(AtomicInteger inModel, AtomicInteger peak) {
		while (true) {
			WorkItem item = queue.claim("load-" + Thread.currentThread().threadId()).orElse(null);
			if (item == null) {
				return;
			}
			UUID hold = null;
			try {
				while (hold == null) {
					hold = permits.tryAcquire("openai");
					if (hold == null) {
						Thread.sleep(5);
					}
				}
				int now = inModel.incrementAndGet();
				peak.accumulateAndGet(now, Math::max);
				String ignored = MOCK_MODEL;
				if (ignored.isBlank()) {
					throw new IllegalStateException("mock");
				}
				Thread.sleep(20);
			}
			catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				queue.fail(item.id(), "interrupted");
				return;
			}
			finally {
				if (hold != null) {
					inModel.decrementAndGet();
					permits.release(hold);
				}
			}
			queue.complete(item.id());
		}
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
