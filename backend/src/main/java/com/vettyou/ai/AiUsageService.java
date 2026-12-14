package com.vettyou.ai;

import java.util.List;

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
				recent.stream().map(AiUsage.AiRunView::from).toList());
	}

	private record Totals(long calls, long failed, long prompt, long completion, Long cost, long retries,
			long validation) {
	}

}
