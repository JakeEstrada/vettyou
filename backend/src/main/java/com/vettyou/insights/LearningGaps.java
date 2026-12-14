package com.vettyou.insights;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class LearningGaps {

	private final JdbcTemplate jdbc;

	LearningGaps(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	List<LearningGap> list(UUID userId) {
		return jdbc.query("""
				select min(r.skill) as skill, r.importance as importance, count(distinct r.posting_id) as postings
				from job_requirements r
				where r.user_id = ?
				  and (
				    r.answer = 'gap'
				    or (
				      r.answer is distinct from 'meets'
				      and exists (
				        select 1 from job_requirement_parts p
				        where p.requirement_id = r.id and p.user_id = r.user_id
				      )
				      and not exists (
				        select 1 from job_requirement_parts p
				        where p.requirement_id = r.id and p.support in ('direct', 'transferable')
				      )
				    )
				  )
				group by lower(trim(r.skill)), r.importance
				order by count(distinct r.posting_id) desc,
				         case when r.importance = 'required' then 0 else 1 end,
				         min(r.skill)
				""", (row, rowNum) -> new LearningGap(row.getString("skill"), row.getString("importance"),
				row.getInt("postings")), userId);
	}

}
