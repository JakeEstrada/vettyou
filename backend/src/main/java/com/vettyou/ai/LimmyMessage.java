package com.vettyou.ai;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "limmy_messages")
public class LimmyMessage {

	public static final String YOU = "you";

	public static final String LIMMY = "limmy";

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(name = "thread_id", nullable = false)
	private UUID threadId;

	@Column(name = "from_role", nullable = false)
	private String fromRole;

	@Column(name = "body", nullable = false)
	private String body;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected LimmyMessage() {
	}

	public LimmyMessage(UUID userId, UUID threadId, String fromRole, String body) {
		this.id = UUID.randomUUID();
		this.userId = userId;
		this.threadId = threadId;
		this.fromRole = fromRole;
		this.body = body;
	}

	@PrePersist
	void onCreate() {
		createdAt = Instant.now();
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public UUID getThreadId() {
		return threadId;
	}

	public String getFromRole() {
		return fromRole;
	}

	public String getBody() {
		return body;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

}
