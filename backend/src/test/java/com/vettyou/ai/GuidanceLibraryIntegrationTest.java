package com.vettyou.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(properties = { "spring.profiles.active=test", "vettyou.speech.api-key=", "vettyou.speech.voice-id=" })
@Testcontainers
class GuidanceLibraryIntegrationTest {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
			DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	private GuidanceLibrary guidance;

	@Autowired
	private JdbcTemplate jdbc;

	@MockitoBean
	private OpenAiClient models;

	@Test
	void seedsCuratedAdviceAndRetrievesResumeTipsWithoutAnEmbeddingCall() {
		when(models.embeddingsEnabled()).thenReturn(false);

		guidance.ensureSeeded();
		Integer count = jdbc.queryForObject("SELECT count(*) FROM guidance_chunks", Integer.class);
		assertThat(count).isGreaterThan(20);

		List<GuidanceChunk> hits = guidance.retrieve("How should I write resume bullets with metrics?");
		assertThat(hits).isNotEmpty();
		String joined = hits.stream().map(chunk -> chunk.quote().toLowerCase()).reduce("", (a, b) -> a + " " + b);
		assertThat(joined).containsAnyOf("resume", "résumé", "bullet", "metric", "hiring", "recruiter", "interview");
		assertThat(GuidanceLibrary.render(hits)).contains("Published guidance").contains("Never invent");

		assertThat(guidance.ensureSeeded()).isZero();
	}

	@Test
	void vectorRetrievalUsesEmbeddingsWhenConfigured() {
		when(models.embeddingsEnabled()).thenReturn(true);
		when(models.embeddingModel()).thenReturn("text-embedding-3-small");
		when(models.embed(anyList())).thenAnswer(invocation -> {
			List<String> texts = invocation.getArgument(0);
			float[][] vectors = new float[texts.size()][1536];
			for (int i = 0; i < texts.size(); i++) {
				vectors[i][0] = texts.get(i).toLowerCase().contains("resume") ? 0.9f : 0.1f;
				vectors[i][1] = 0.2f;
			}
			return vectors;
		});
		guidance.ensureSeeded();

		List<GuidanceChunk> hits = guidance.retrieve("resume advice for screening");
		assertThat(hits).isNotEmpty();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM guidance_chunks WHERE embedding IS NOT NULL", Integer.class))
			.isGreaterThan(0);
		assertThat(hits.stream().map(GuidanceChunk::id).distinct().count()).isEqualTo(hits.size());
		assertThat(hits.stream().map(GuidanceChunk::chunkKey).noneMatch(key -> key.contains(UUID.randomUUID().toString())))
			.isTrue();
	}

}
