package com.vettyou.interview;

import java.util.UUID;

public record InterviewQuestionResponse(
		UUID id,
		UUID postingId,
		String requirementId,
		String requirementText,
		String support,
		String question,
		String status,
		String setting,
		UUID knowledgeEntryId,
		String knowledgeStatus) {

	static InterviewQuestionResponse from(InterviewQuestion row, String knowledgeStatus) {
		return new InterviewQuestionResponse(row.getId(), row.getPostingId(), row.getRequirementId(),
				row.getRequirementText(), row.getSupport(), row.getQuestion(), row.getStatus(), row.getSetting(),
				row.getKnowledgeEntryId(), knowledgeStatus);
	}

}
