package com.vettyou.ai;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiUsageService {

	private final AiRunRepository runs;

	private final JdbcTemplate jdbc;

	public AiUsageService(AiRunRepository runs, JdbcTemplate jdbc) {
		this.runs = runs;
		this.jdbc = jdbc;
	}

	@Transactional(readOnly = true)
	public AiUsage usage() {
		List<AiRun> recent = runs.findTop20ByOrderByCreatedAtDesc();
		Totals totals = jdbc.queryForObject("""
				select count(*),
				       count(*) filter (where status = 'failed'),
				       coalesce(sum(prompt_tokens), 0),
				       coalesce(sum(completion_tokens), 0),
				       sum(estimated_cost_micros),
				       coalesce(sum(retries), 0),
				       coalesce(sum(validation_failures), 0)
				from ai_runs
				""", (rs, row) -> new Totals(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4),
				rs.getObject(5) == null ? null : rs.getLong(5), rs.getLong(6), rs.getLong(7)));
		List<AiUsage.Step> steps = jdbc.query("""
				select prompt_version,
				       count(*),
				       count(*) filter (where status = 'failed'),
				       coalesce(sum(prompt_tokens), 0),
				       coalesce(sum(completion_tokens), 0)
				from ai_runs
				group by prompt_version
				order by count(*) desc, prompt_version
				""", (rs, row) -> new AiUsage.Step(rs.getString(1), rs.getLong(2), rs.getLong(3), rs.getLong(4),
				rs.getLong(5)));
		Totals safe = totals == null ? new Totals(0, 0, 0, 0, null, 0, 0) : totals;
		return new AiUsage(ModelPrices.VERSION, AiUsage.NOTE, safe.calls(), safe.failed(), safe.prompt(),
				safe.completion(), safe.cost(), safe.retries(), safe.validation(), steps,
				recent.stream().map(AiUsage.AiRunView::from).toList(), generations(null, 20));
	}

	/** The same totals for one posting of one account, for that account's own package page. */
	@Transactional(readOnly = true)
	public Optional<AiUsage.Generation> generation(UUID userId, UUID postingId) {
		return generations(new Filter(userId, postingId), 1).stream().findFirst();
	}

	private List<AiUsage.Generation> generations(Filter filter, int limit) {
		String where = filter == null ? "posting_id is not null" : "posting_id = ? and user_id = ?";
		Object[] args = filter == null ? new Object[] { limit } : new Object[] { filter.postingId(), filter.userId(), limit };
		List<AiUsage.Generation> rows = jdbc.query("""
				select posting_id,
				       count(distinct tailor_run_id),
				       count(*),
				       count(*) filter (where status = 'failed'),
				       coalesce(sum(prompt_tokens), 0),
				       coalesce(sum(completion_tokens), 0),
				       sum(estimated_cost_micros),
				       sum(estimated_cost_micros) filter (where kind = 'embedding'),
				       sum(estimated_cost_micros) filter (where retries > 0),
				       coalesce(sum(retries), 0),
				       coalesce(sum(validation_failures), 0),
				       coalesce(sum(duration_ms), 0),
				       coalesce(extract(epoch from (max(created_at)
				           - min(created_at - duration_ms * interval '1 millisecond'))) * 1000, 0),
				       min(created_at),
				       max(created_at)
				from ai_runs
				where %s
				group by posting_id
				order by max(created_at) desc
				limit ?
				""".formatted(where), (rs, row) -> new AiUsage.Generation(rs.getObject(1, UUID.class), rs.getLong(2),
				rs.getLong(3), rs.getLong(4), rs.getLong(5), rs.getLong(6), nullableLong(rs, 7), nullableLong(rs, 8),
				nullableLong(rs, 9), rs.getLong(10), rs.getLong(11), rs.getLong(12), Math.round(rs.getDouble(13)),
				rs.getTimestamp(14).toInstant(), rs.getTimestamp(15).toInstant(), List.of()), args);
		List<AiUsage.Generation> withStages = new ArrayList<>();
		for (AiUsage.Generation generation : rows) {
			String stageWhere = filter == null ? "posting_id = ?" : "posting_id = ? and user_id = ?";
			Object[] stageArgs = filter == null ? new Object[] { generation.postingId() }
					: new Object[] { generation.postingId(), filter.userId() };
			List<AiUsage.Stage> stages = jdbc.query("""
					select stage,
					       count(*),
					       coalesce(sum(prompt_tokens), 0),
					       coalesce(sum(completion_tokens), 0),
					       sum(estimated_cost_micros),
					       coalesce(sum(duration_ms), 0),
					       coalesce(sum(validation_failures), 0)
					from ai_runs
					where %s
					group by stage
					order by min(created_at)
					""".formatted(stageWhere), (rs, row) -> new AiUsage.Stage(rs.getString(1), rs.getLong(2),
					rs.getLong(3), rs.getLong(4), nullableLong(rs, 5), rs.getLong(6), rs.getLong(7)), stageArgs);
			withStages.add(new AiUsage.Generation(generation.postingId(), generation.tailorRuns(), generation.calls(),
					generation.failed(), generation.promptTokens(), generation.completionTokens(),
					generation.estimatedCostMicros(), generation.embeddingCostMicros(), generation.retryCostMicros(),
					generation.retries(), generation.validationFailures(), generation.modelMs(), generation.spanMs(),
					generation.firstAt(), generation.lastAt(), stages));
		}
		return List.copyOf(withStages);
	}

	private static Long nullableLong(ResultSet rs, int column) throws SQLException {
		long value = rs.getLong(column);
		return rs.wasNull() ? null : value;
	}

	private record Filter(UUID userId, UUID postingId) {
	}

	private record Totals(long calls, long failed, long prompt, long completion, Long cost, long retries,
			long validation) {
	}

}
