package com.vettyou.interview;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "interview_questions")
public class InterviewQuestion {

	public static final String OPEN = "open";

	public static final String ANSWERED = "answered";

	public static final String DISMISSED = "dismissed";

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(name = "posting_id", nullable = false)
	private UUID postingId;

	@Column(name = "requirement_id", nullable = false)
	private String requirementId;

	@Column(name = "requirement_text", nullable = false)
	private String requirementText;

	@Column(nullable = false)
	private String support;

	@Column(nullable = false)
	private String question;

	@Column(nullable = false)
	private String status;

	@Column
	private String setting;

	@Column(name = "knowledge_entry_id")
	private UUID knowledgeEntryId;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected InterviewQuestion() {
	}

	static InterviewQuestion open(UUID userId, UUID postingId, InterviewQuestions.Ask ask) {
		InterviewQuestion row = new InterviewQuestion();
		row.id = UUID.randomUUID();
		row.userId = userId;
		row.postingId = postingId;
		row.status = OPEN;
		row.apply(ask);
		return row;
	}

	void apply(InterviewQuestions.Ask ask) {
		this.requirementId = ask.requirementId();
		this.requirementText = ask.requirementText();
		this.support = ask.support();
		this.question = ask.question();
	}

	void answer(String setting, UUID knowledgeEntryId) {
		this.setting = setting;
		this.knowledgeEntryId = knowledgeEntryId;
		this.status = ANSWERED;
	}

	void dismiss() {
		this.status = DISMISSED;
	}

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		if (id == null) {
			id = UUID.randomUUID();
		}
		createdAt = now;
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public UUID getPostingId() {
		return postingId;
	}

	public String getRequirementId() {
		return requirementId;
	}

	public String getRequirementText() {
		return requirementText;
	}

	public String getSupport() {
		return support;
	}

	public String getQuestion() {
		return question;
	}

	public String getStatus() {
		return status;
	}

	public String getSetting() {
		return setting;
	}

	public UUID getKnowledgeEntryId() {
		return knowledgeEntryId;
	}

}
