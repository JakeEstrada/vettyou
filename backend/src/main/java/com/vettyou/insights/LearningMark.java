package com.vettyou.insights;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A person's mark on a gap. It is not evidence and it is not a knowledge entry. */
@Entity
@Table(name = "learning_marks")
public class LearningMark {

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(name = "skill_key", nullable = false)
	private String skillKey;

	@Column(nullable = false)
	private String importance;

	@Column(nullable = false)
	private String status;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected LearningMark() {
	}

	static LearningMark create(UUID userId, String skillKey, String importance, String status) {
		LearningMark mark = new LearningMark();
		mark.id = UUID.randomUUID();
		mark.userId = userId;
		mark.skillKey = skillKey;
		mark.importance = importance;
		mark.status = status;
		mark.createdAt = Instant.now();
		mark.updatedAt = mark.createdAt;
		return mark;
	}

	void status(String status) {
		this.status = status;
		updatedAt = Instant.now();
	}

	public String getSkillKey() {
		return skillKey;
	}

	public String getImportance() {
		return importance;
	}

	public String getStatus() {
		return status;
	}

}
