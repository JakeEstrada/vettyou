package com.vettyou.insights;

import java.util.List;

public record LearningBoard(List<LearningGapResponse> gaps, String note) {

	static final String NOTE = "These are requirements on postings you saved that are not supported by your evidence. A learning mark is not experience. It does not enter the record and it does not change a score.";

}
