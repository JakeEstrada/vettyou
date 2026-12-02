package com.vettyou.tailor;

import java.util.ArrayList;
import java.util.List;

import com.vettyou.matching.SourceLine;

/**
 * Analyze, match, write, review, and revise. The caller saves the analysis and the evidence map and passes them back
 * in, so a revision does not reread the posting.
 */
public final class TailorWorkflow {

	private static final int REVISIONS = 2;

	private final TailorAgents agents;

	public TailorWorkflow(TailorAgents agents) {
		this.agents = agents;
	}

	public MatchStage match(String posting, List<SourceLine> lines) {
		List<RequirementItem> requirements = agents.analyze(posting);
		return new MatchStage(requirements, agents.match(posting, requirements, lines));
	}

	public WriteResult write(String posting, List<RequirementItem> requirements, List<RequirementMatch> matches,
			List<SourceLine> lines) {
		List<RequirementMatch> current = matches;
		List<DraftVersion> versions = new ArrayList<>();
		List<Finding> feedback = List.of();
		for (int pass = 0; pass <= REVISIONS; pass++) {
			List<DraftBullet> bullets = agents.write(requirements, current, lines, feedback);
			Review review = agents.review(posting, requirements, current, lines, bullets);
			versions.add(new DraftVersion(bullets, review,
					TailorScore.records(requirements, current),
					TailorScore.draft(requirements, current, bullets, review.findings())));
			feedback = TailorChecks.actionable(review.findings());
			if (feedback.isEmpty() || pass == REVISIONS) {
				break;
			}
			if (review.overlookedEvidence()) {
				current = agents.match(posting, requirements, lines);
			}
		}
		return new WriteResult(current, List.copyOf(versions));
	}

	public DraftVersion review(String posting, List<RequirementItem> requirements, List<RequirementMatch> matches,
			List<SourceLine> lines, List<DraftBullet> bullets) {
		Review review = agents.review(posting, requirements, matches, lines, bullets);
		return new DraftVersion(bullets, review, TailorScore.records(requirements, matches),
				TailorScore.draft(requirements, matches, bullets, review.findings()));
	}

	public record MatchStage(List<RequirementItem> requirements, List<RequirementMatch> matches, List<VectorHit> nearest) {

		public MatchStage(List<RequirementItem> requirements, List<RequirementMatch> matches) {
			this(requirements, matches, List.of());
		}
	}

	public record DraftVersion(List<DraftBullet> bullets, Review review, Scoreboard records, Scoreboard draft) {
	}

	public record WriteResult(List<RequirementMatch> matches, List<DraftVersion> versions) {
	}

}
