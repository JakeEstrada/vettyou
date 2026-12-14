package com.vettyou.insights;

public record LearningGapResponse(String skill, String importance, int postings, String mark) {

	static LearningGapResponse from(LearningGap gap, String mark) {
		return new LearningGapResponse(gap.skill(), gap.importance(), gap.postings(), mark);
	}

}
