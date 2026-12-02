package com.vettyou.tailor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.vettyou.ai.OpenAiClient;
import com.vettyou.matching.SourceLine;

/** Embeds saved lines into pgvector and returns the nearest lines for each requirement. */
@Component
public class EvidenceVectorStore {

	private static final int NEAREST = 3;

	private final JdbcTemplate jdbc;

	private final OpenAiClient ai;

	public EvidenceVectorStore(JdbcTemplate jdbc, OpenAiClient ai) {
		this.jdbc = jdbc;
		this.ai = ai;
	}

	public List<VectorHit> nearest(UUID userId, List<RequirementItem> requirements, List<SourceLine> lines) {
		if (!ai.embeddingsEnabled() || userId == null || requirements.isEmpty() || lines.isEmpty()) {
			return List.of();
		}
		Map<String, SourceLine> current = new LinkedHashMap<>();
		for (SourceLine line : lines) {
			current.putIfAbsent(key(line.text()), line);
		}
		List<String> missingKeys = new ArrayList<>();
		List<String> missingTexts = new ArrayList<>();
		List<String> stored = jdbc.queryForList("SELECT line_key FROM evidence_embeddings WHERE user_id = ?",
				String.class, userId);
		for (Map.Entry<String, SourceLine> entry : current.entrySet()) {
			if (!stored.contains(entry.getKey())) {
				missingKeys.add(entry.getKey());
				missingTexts.add(entry.getValue().text());
			}
		}
		if (!missingTexts.isEmpty()) {
			float[][] vectors = ai.embed(missingTexts);
			for (int i = 0; i < missingTexts.size(); i++) {
				SourceLine line = current.get(missingKeys.get(i));
				jdbc.update("""
						INSERT INTO evidence_embeddings (id, user_id, line_key, kind, line_text, embedding, updated_at)
						VALUES (?, ?, ?, ?, ?, cast(? as vector), now())
						ON CONFLICT (user_id, line_key) DO UPDATE
						SET line_text = EXCLUDED.line_text, embedding = EXCLUDED.embedding, kind = EXCLUDED.kind,
						    updated_at = now()
						""", UUID.randomUUID(), userId, missingKeys.get(i), line.kind(), line.text(),
						literal(vectors[i]));
			}
		}
		List<String> queries = requirements.stream().map(RequirementItem::text).toList();
		float[][] queryVectors = ai.embed(queries);
		List<VectorHit> hits = new ArrayList<>();
		for (int i = 0; i < requirements.size(); i++) {
			String vector = literal(queryVectors[i]);
			List<Row> rows = jdbc.query("""
					SELECT line_text, embedding <=> cast(? as vector) AS distance
					FROM evidence_embeddings
					WHERE user_id = ?
					ORDER BY embedding <=> cast(? as vector)
					LIMIT ?
					""", (rs, row) -> new Row(rs.getString(1), rs.getDouble(2)), vector, userId, vector, NEAREST);
			for (Row row : rows) {
				SourceLine line = current.get(key(row.text()));
				if (line == null || row.distance() > 0.5) {
					continue;
				}
				hits.add(new VectorHit(requirements.get(i).id(), line.id(), line.text(), row.distance()));
			}
		}
		return List.copyOf(hits);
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
		return text.append(']').toString();
	}

	private static String key(String text) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private record Row(String text, double distance) {
	}

}
