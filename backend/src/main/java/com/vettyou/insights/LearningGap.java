package com.vettyou.insights;

/** A requirement on this account's postings that is not supported. The skill text is copied from the posting. */
record LearningGap(String skill, String importance, int postings) {

	String key() {
		return LearningService.key(skill);
	}

}
