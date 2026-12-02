package com.vettyou.tailor;

import java.util.List;

import com.vettyou.matching.SourceLine;

/** The four roles. A failed check retries that role only. */
public interface TailorAgents {

	List<RequirementItem> analyze(String posting);

	List<RequirementMatch> match(String posting, List<RequirementItem> requirements, List<SourceLine> lines);

	default List<RequirementMatch> match(String posting, List<RequirementItem> requirements, List<SourceLine> lines,
			List<VectorHit> nearest) {
		return match(posting, requirements, lines);
	}

	List<DraftBullet> write(List<RequirementItem> requirements, List<RequirementMatch> matches, List<SourceLine> lines,
			List<Finding> feedback);

	Review review(String posting, List<RequirementItem> requirements, List<RequirementMatch> matches,
			List<SourceLine> lines, List<DraftBullet> bullets);

}
