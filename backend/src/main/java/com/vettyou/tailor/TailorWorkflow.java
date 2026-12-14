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

	private final JobParser parser;

	private final ExperienceMatcher matcher;

	private final ResumeWriter writer;

	private final RecruiterReviewer reviewer;

	public TailorWorkflow(TailorAgents agents) {
		this.parser = new JobParser(agents);
		this.matcher = new ExperienceMatcher(agents);
		this.writer = new ResumeWriter(agents);
		this.reviewer = new RecruiterReviewer(agents);
	}

	public MatchStage match(String posting, List<SourceLine> lines) {
		List<RequirementItem> requirements = parser.parse(posting);
		return new MatchStage(requirements, matcher.match(posting, requirements, lines));
	}

	public WriteResult write(String posting, List<RequirementItem> requirements, List<RequirementMatch> matches,
			List<SourceLine> lines) {
		List<RequirementMatch> current = matches;
		List<DraftVersion> versions = new ArrayList<>();
		List<Finding> feedback = List.of();
		for (int pass = 0; pass <= REVISIONS; pass++) {
			List<DraftBullet> bullets = writer.write(requirements, current, lines, feedback);
			Review review = reviewer.review(posting, requirements, current, lines, bullets);
			versions.add(new DraftVersion(bullets, review,
					ScoringEngine.records(requirements, current),
					ScoringEngine.draft(requirements, current, bullets, review.findings())));
			feedback = FeedbackAnalyzer.actionable(review.findings());
			if (feedback.isEmpty() || pass == REVISIONS) {
				break;
			}
			if (review.overlookedEvidence()) {
				current = matcher.match(posting, requirements, lines);
			}
		}
		return new WriteResult(current, List.copyOf(versions));
	}

	public DraftVersion review(String posting, List<RequirementItem> requirements, List<RequirementMatch> matches,
			List<SourceLine> lines, List<DraftBullet> bullets) {
		Review review = reviewer.review(posting, requirements, matches, lines, bullets);
		return new DraftVersion(bullets, review, ScoringEngine.records(requirements, matches),
				ScoringEngine.draft(requirements, matches, bullets, review.findings()));
	}

	public record MatchStage(List<RequirementItem> requirements, List<RequirementMatch> matches, List<VectorHit> nearest) {

		public MatchStage(List<RequirementItem> requirements, List<RequirementMatch> matches) {
			this(requirements, matches, List.of());
		}

		public List<Gap> gaps() {
			return GapAnalyzer.analyze(requirements, matches);
		}
	}

	public record DraftVersion(List<DraftBullet> bullets, Review review, Scoreboard records, Scoreboard draft) {
	}

	public record WriteResult(List<RequirementMatch> matches, List<DraftVersion> versions) {
	}

}
