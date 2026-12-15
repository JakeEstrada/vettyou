package com.vettyou.auth;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "user_identities", uniqueConstraints = @UniqueConstraint(columnNames = { "provider", "provider_subject" }))
public class UserIdentity {

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(nullable = false)
	private String provider;

	@Column(name = "provider_subject", nullable = false)
	private String providerSubject;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected UserIdentity() {
	}

	public static UserIdentity create(UUID userId, String provider, String providerSubject) {
		UserIdentity identity = new UserIdentity();
		identity.userId = userId;
		identity.provider = provider;
		identity.providerSubject = providerSubject;
		return identity;
	}

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		createdAt = Instant.now();
	}

	public UUID getUserId() {
		return userId;
	}

	public String getProvider() {
		return provider;
	}

}
