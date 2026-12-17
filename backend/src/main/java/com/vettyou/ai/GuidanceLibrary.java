package com.vettyou.ai;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Loads curated hiring guidance and retrieves a few excerpts for Limmy. Rows are product guidance, not a person's
 * Career Library.
 */
@Component
public class GuidanceLibrary {

	static final String EMBEDDING_VERSION = "1";

	private static final int LIMIT = 4;

	private static final Logger log = LoggerFactory.getLogger(GuidanceLibrary.class);

	private final JdbcTemplate jdbc;

	private final OpenAiClient ai;

	private final JsonMapper json;

	public GuidanceLibrary(JdbcTemplate jdbc, OpenAiClient ai, JsonMapper json) {
		this.jdbc = jdbc;
		this.ai = ai;
		this.json = json;
	}

	@Transactional
	public int ensureSeeded() {
		Integer count = jdbc.queryForObject("SELECT count(*) FROM guidance_chunks", Integer.class);
		if (count != null && count > 0) {
			return 0;
		}
		SeedFile seed = readSeed();
		int inserted = 0;
		for (SeedChunk chunk : seed.chunks()) {
			inserted += jdbc.update("""
					INSERT INTO guidance_chunks
					    (id, chunk_key, topic, title, channel, url, quote, source_note, updated_at)
					VALUES (?, ?, ?, ?, ?, ?, ?, ?, now())
					ON CONFLICT (chunk_key) DO NOTHING
					""", UUID.randomUUID(), chunk.id(), chunk.topic(), chunk.title(), chunk.channel(), chunk.url(),
					chunk.quote(), chunk.sourceNote());
		}
		log.info("Seeded {} guidance chunks from {}", inserted, seed.createdFrom());
		return inserted;
	}

	@Transactional
	public List<GuidanceChunk> retrieve(String question) {
		ensureSeeded();
		String q = question == null ? "" : question.strip();
		if (q.isBlank()) {
			return List.of();
		}
		embedMissing();
		List<GuidanceChunk> hits = new ArrayList<>();
		Set<String> seen = new LinkedHashSet<>();
		if (ai.embeddingsEnabled()) {
			for (GuidanceChunk chunk : byVector(q)) {
				if (seen.add(chunk.chunkKey())) {
					hits.add(chunk);
				}
			}
		}
		for (GuidanceChunk chunk : byWords(q)) {
			if (seen.add(chunk.chunkKey())) {
				hits.add(chunk);
			}
			if (hits.size() >= LIMIT) {
				break;
			}
		}
		if (hits.size() < LIMIT) {
			for (GuidanceChunk chunk : byTokens(q)) {
				if (seen.add(chunk.chunkKey())) {
					hits.add(chunk);
				}
				if (hits.size() >= LIMIT) {
					break;
				}
			}
		}
		return hits.size() <= LIMIT ? hits : hits.subList(0, LIMIT);
	}

	static String render(List<GuidanceChunk> chunks) {
		if (chunks == null || chunks.isEmpty()) {
			return "";
		}
		StringBuilder text = new StringBuilder();
		text.append("Published guidance (not this person's record). Use it for coaching tips only. ");
		text.append("Never treat a quote as a fact about this person. Never invent skills, titles, dates, metrics, ");
		text.append("credentials, or clearances from guidance. Sources may lean technical — adapt to their profession.\n");
		for (GuidanceChunk chunk : chunks) {
			text.append("- Topic: ").append(chunk.topic()).append(". Source: ").append(chunk.channel());
			text.append(" — ").append(chunk.title()).append('\n');
			text.append("  Quote: ").append(chunk.quote().strip()).append('\n');
		}
		return text.toString();
	}

	private void embedMissing() {
		if (!ai.embeddingsEnabled()) {
			return;
		}
		List<Row> missing = jdbc.query("""
				SELECT id, quote FROM guidance_chunks WHERE embedding IS NULL ORDER BY created_at
				""", (rs, row) -> new Row(rs.getObject("id", UUID.class), rs.getString("quote")));
		if (missing.isEmpty()) {
			return;
		}
		final int batch = 32;
		for (int start = 0; start < missing.size(); start += batch) {
			List<Row> slice = missing.subList(start, Math.min(start + batch, missing.size()));
			float[][] vectors = ai.embed(slice.stream().map(Row::quote).toList());
			for (int i = 0; i < slice.size(); i++) {
				Row row = slice.get(i);
				String literal = literal(vectors[i]);
				jdbc.update("""
						UPDATE guidance_chunks
						SET embedding = cast(? as vector), embedding_model = ?, embedding_version = ?, updated_at = now()
						WHERE id = ?
						""", literal, ai.embeddingModel(), EMBEDDING_VERSION, row.id());
			}
		}
	}

	private List<GuidanceChunk> byVector(String question) {
		float[] vector = ai.embed(List.of(question))[0];
		return jdbc.query("""
				SELECT id, chunk_key, topic, title, channel, url, quote, source_note
				FROM guidance_chunks
				WHERE embedding IS NOT NULL
				ORDER BY embedding <=> cast(? as vector)
				LIMIT ?
				""", (rs, row) -> map(rs), literal(vector), LIMIT);
	}

	private List<GuidanceChunk> byWords(String question) {
		return jdbc.query("""
				SELECT id, chunk_key, topic, title, channel, url, quote, source_note
				FROM guidance_chunks
				WHERE quote_tsv @@ plainto_tsquery('english', ?)
				ORDER BY ts_rank(quote_tsv, plainto_tsquery('english', ?)) DESC
				LIMIT ?
				""", (rs, row) -> map(rs), question, question, LIMIT);
	}

	private List<GuidanceChunk> byTokens(String question) {
		String needle = question.toLowerCase(Locale.ROOT);
		List<GuidanceChunk> all = jdbc.query("""
				SELECT id, chunk_key, topic, title, channel, url, quote, source_note
				FROM guidance_chunks
				""", (rs, row) -> map(rs));
		List<GuidanceChunk> hits = new ArrayList<>();
		for (GuidanceChunk chunk : all) {
			String hay = (chunk.topic() + " " + chunk.quote()).toLowerCase(Locale.ROOT);
			int score = 0;
			for (String token : needle.split("\\W+")) {
				if (token.length() < 4) {
					continue;
				}
				if (hay.contains(token)) {
					score++;
				}
			}
			if (score >= 2) {
				hits.add(chunk);
			}
			if (hits.size() >= LIMIT) {
				break;
			}
		}
		return hits;
	}

	private GuidanceChunk map(java.sql.ResultSet rs) throws java.sql.SQLException {
		return new GuidanceChunk(rs.getObject("id", UUID.class), rs.getString("chunk_key"), rs.getString("topic"),
				rs.getString("title"), rs.getString("channel"), rs.getString("url"), rs.getString("quote"),
				rs.getString("source_note"));
	}

	private SeedFile readSeed() {
		try (InputStream in = new ClassPathResource("guidance/seed.json").getInputStream()) {
			JsonNode root = json.readTree(in);
			List<SeedChunk> chunks = new ArrayList<>();
			for (JsonNode node : root.path("chunks")) {
				chunks.add(new SeedChunk(node.path("id").asText(), node.path("topic").asText(),
						node.path("title").asText(), node.path("channel").asText(), node.path("url").asText(),
						node.path("quote").asText(), node.path("sourceNote").asText("")));
			}
			return new SeedFile(root.path("createdFrom").asText(""), chunks);
		}
		catch (IOException ex) {
			throw new IllegalStateException("guidance/seed.json is missing or unreadable", ex);
		}
	}

	static String literal(float[] vector) {
		StringBuilder text = new StringBuilder(vector.length * 8);
		text.append('[');
		for (int i = 0; i < vector.length; i++) {
			if (i > 0) {
				text.append(',');
			}
			text.append(vector[i]);
		}
		text.append(']');
		return text.toString();
	}

	private record Row(UUID id, String quote) {
	}

	private record SeedChunk(String id, String topic, String title, String channel, String url, String quote,
			String sourceNote) {
	}

	private record SeedFile(String createdFrom, List<SeedChunk> chunks) {
	}

}
