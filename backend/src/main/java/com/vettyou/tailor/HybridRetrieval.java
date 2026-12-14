package com.vettyou.tailor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.vettyou.matching.SourceLine;
import com.vettyou.tailor.HybridRanker.Item;

/**
 * Exact names, Postgres word search, and pgvector, fused for one account. A hit must be one of the lines passed in.
 * Nearness does not prove the person did the work.
 */
@Component
public class HybridRetrieval {

	private final EvidenceVectorStore vectors;

	private final JdbcTemplate jdbc;

	private final int rrfK;

	private final int limit;

	public HybridRetrieval(EvidenceVectorStore vectors, JdbcTemplate jdbc,
			@Value("${vettyou.retrieval.rrf-k:60}") int rrfK, @Value("${vettyou.retrieval.limit:5}") int limit) {
		this.vectors = vectors;
		this.jdbc = jdbc;
		this.rrfK = rrfK;
		this.limit = limit;
	}

	public List<VectorHit> search(UUID userId, List<RequirementItem> requirements, List<SourceLine> lines) {
		return search(userId, requirements, lines, RetrievalFilter.ALL);
	}

	public List<VectorHit> search(UUID userId, List<RequirementItem> requirements, List<SourceLine> lines,
			RetrievalFilter filter) {
		if (userId == null || requirements == null || requirements.isEmpty() || lines == null || lines.isEmpty()) {
			return List.of();
		}
		RetrievalFilter active = filter == null ? RetrievalFilter.ALL : filter;
		List<SourceLine> allowed = lines.stream().filter(active::allows).toList();
		if (allowed.isEmpty()) {
			return List.of();
		}
		List<VectorHit> nearest = vectors.nearest(userId, requirements, allowed);
		List<VectorHit> fused = new ArrayList<>();
		for (RequirementItem requirement : requirements) {
			String query = requirement.text() + " " + requirement.quote();
			List<Item> hits = HybridRanker.fuse(
					List.of(ExactChannel.matches(query, allowed), words(userId, requirement, allowed),
							nearby(requirement, nearest)),
					rrfK, limit);
			for (Item hit : hits) {
				if (!ExactChannel.keeps(query, hit.text())) {
					continue;
				}
				fused.add(new VectorHit(requirement.id(), hit.id(), hit.text(), hit.distance(), hit.reason()));
			}
		}
		return List.copyOf(fused);
	}

	private List<Item> words(UUID userId, RequirementItem requirement, List<SourceLine> lines) {
		String query = requirement.text() == null ? "" : requirement.text().strip();
		if (query.isBlank()) {
			return List.of();
		}
		try {
			List<String> found = jdbc.query("""
					SELECT line_text
					FROM evidence_embeddings
					WHERE user_id = ?
					  AND line_tsv @@ plainto_tsquery('english', ?)
					ORDER BY ts_rank(line_tsv, plainto_tsquery('english', ?)) DESC
					LIMIT ?
					""", (rs, row) -> rs.getString(1), userId, query, query, limit);
			List<Item> hits = new ArrayList<>();
			for (String text : found) {
				lines.stream().filter(line -> line.text().equals(text)).findFirst().ifPresent(line -> hits
					.add(new Item(line.id(), line.text(), "word match", -1)));
			}
			return hits;
		}
		catch (DataAccessException ex) {
			return List.of();
		}
	}

	private static List<Item> nearby(RequirementItem requirement, List<VectorHit> nearest) {
		List<Item> hits = new ArrayList<>();
		for (VectorHit hit : nearest) {
			if (requirement.id().equals(hit.requirementId())) {
				hits.add(new Item(hit.sourceId(), hit.text(), "nearby wording", hit.distance()));
			}
		}
		return hits;
	}

}
