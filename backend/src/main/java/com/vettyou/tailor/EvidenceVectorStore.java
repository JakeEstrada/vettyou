package com.vettyou.tailor;

import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.vettyou.ai.OpenAiClient;
import com.vettyou.common.LineText;
import com.vettyou.matching.SourceLine;

/** Embeds saved lines into pgvector and returns the nearest lines for each requirement. */
@Component
public class EvidenceVectorStore {

	private static final int NEAREST = 3;

	static final String EMBEDDING_VERSION = "1";

	private final JdbcTemplate jdbc;

	private final OpenAiClient ai;

	public EvidenceVectorStore(JdbcTemplate jdbc, OpenAiClient ai) {
		this.jdbc = jdbc;
		this.ai = ai;
	}

	public List<VectorHit> nearest(UUID userId, List<RequirementItem> requirements, List<SourceLine> lines) {
		if (!ai.embeddingsEnabled() || userId == null || requirements.isEmpty()) {
			return List.of();
		}
		if (lines.isEmpty()) {
			jdbc.update("DELETE FROM evidence_embeddings WHERE user_id = ?", userId);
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
		for (String key : stored) {
			if (!current.containsKey(key)) {
				jdbc.update("DELETE FROM evidence_embeddings WHERE user_id = ? AND line_key = ?", userId, key);
			}
		}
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
				int index = i;
				jdbc.update("""
						INSERT INTO evidence_embeddings
						    (id, user_id, line_key, kind, line_text, embedding, updated_at, source_id, embedding_model, embedding_version)
						VALUES (?, ?, ?, ?, ?, cast(? as vector), now(), ?, ?, ?)
						ON CONFLICT (user_id, line_key) DO UPDATE
						SET line_text = EXCLUDED.line_text, embedding = EXCLUDED.embedding, kind = EXCLUDED.kind,
						    source_id = EXCLUDED.source_id, embedding_model = EXCLUDED.embedding_model,
						    embedding_version = EXCLUDED.embedding_version, updated_at = now()
						""", ps -> {
					ps.setObject(1, UUID.randomUUID());
					ps.setObject(2, userId);
					ps.setString(3, missingKeys.get(index));
					ps.setString(4, line.kind());
					ps.setString(5, line.text());
					ps.setString(6, literal(vectors[index]));
					if (line.sourceId() == null) {
						ps.setNull(7, Types.OTHER);
					}
					else {
						ps.setObject(7, line.sourceId());
					}
					ps.setString(8, ai.embeddingModel());
					ps.setString(9, EMBEDDING_VERSION);
				});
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

	public void forget(UUID userId, String lineKey) {
		if (userId == null || lineKey == null || lineKey.isBlank()) {
			return;
		}
		jdbc.update("DELETE FROM evidence_embeddings WHERE user_id = ? AND line_key = ?", userId, lineKey);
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
		return LineText.sha256(text);
	}

	private record Row(String text, double distance) {
	}

}
