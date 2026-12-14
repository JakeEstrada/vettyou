package com.vettyou.insights;

import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vettyou.common.InvalidFieldsException;

@Service
public class LearningService {

	private final LearningGaps gaps;

	private final LearningMarkRepository marks;

	public LearningService(LearningGaps gaps, LearningMarkRepository marks) {
		this.gaps = gaps;
		this.marks = marks;
	}

	static String key(String skill) {
		return skill == null ? "" : skill.trim().toLowerCase(Locale.ROOT);
	}

	@Transactional(readOnly = true)
	public LearningBoard board(UUID userId) {
		return new LearningBoard(gaps.list(userId).stream().map(gap -> LearningGapResponse.from(gap, markOf(userId, gap))).toList(),
				LearningBoard.NOTE);
	}

	@Transactional
	public LearningGapResponse mark(UUID userId, LearningMarkRequest request) {
		String key = key(request.skill());
		LearningGap gap = gaps.list(userId)
			.stream()
			.filter(row -> row.key().equals(key) && row.importance().equals(request.importance()))
			.findFirst()
			.orElseThrow(() -> new InvalidFieldsException("skill", "That requirement is not an open gap on a saved posting."));
		LearningMark mark = marks.findByUserIdAndSkillKeyAndImportance(userId, key, request.importance())
			.orElseGet(() -> LearningMark.create(userId, key, request.importance(), request.status()));
		mark.status(request.status());
		marks.save(mark);
		return LearningGapResponse.from(gap, request.status());
	}

	private String markOf(UUID userId, LearningGap gap) {
		return marks.findByUserIdAndSkillKeyAndImportance(userId, gap.key(), gap.importance())
			.map(LearningMark::getStatus)
			.orElse(null);
	}

}
