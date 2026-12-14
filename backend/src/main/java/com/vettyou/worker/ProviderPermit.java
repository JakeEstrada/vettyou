package com.vettyou.worker;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cross-process cap on provider calls. Postgres holds the count. A crashed holder is dropped after the lease.
 */
@Component
public class ProviderPermit {

	private final JdbcTemplate jdbc;

	private final ProcessIdentity identity;

	private final int maxInFlight;

	private final int permitSeconds;

	public ProviderPermit(JdbcTemplate jdbc, ProcessIdentity identity,
			@Value("${vettyou.ai.max-in-flight:1}") int maxInFlight,
			@Value("${vettyou.ai.permit-seconds:360}") int permitSeconds) {
		this.jdbc = jdbc;
		this.identity = identity;
		this.maxInFlight = Math.max(1, maxInFlight);
		this.permitSeconds = Math.max(30, permitSeconds);
	}

	public int maxInFlight() {
		return maxInFlight;
	}

	@Transactional
	public UUID tryAcquire(String name) {
		lock(name);
		dropExpired(name);
		Integer inUse = jdbc.queryForObject("SELECT count(*) FROM provider_holds WHERE name = ?", Integer.class, name);
		if (inUse != null && inUse >= maxInFlight) {
			return null;
		}
		UUID id = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO provider_holds (id, name, holder, expires_at)
				VALUES (?, ?, ?, now() + (? * interval '1 second'))
				""", id, name, identity.instanceId(), permitSeconds);
		return id;
	}

	@Transactional
	public void release(UUID id) {
		if (id != null) {
			jdbc.update("DELETE FROM provider_holds WHERE id = ?", id);
		}
	}

	@Transactional
	public int inUse(String name) {
		lock(name);
		dropExpired(name);
		Integer inUse = jdbc.queryForObject("SELECT count(*) FROM provider_holds WHERE name = ?", Integer.class, name);
		return inUse == null ? 0 : inUse;
	}

	private void lock(String name) {
		jdbc.queryForList("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "vettyou-permit-" + name);
	}

	private void dropExpired(String name) {
		jdbc.update("DELETE FROM provider_holds WHERE name = ? AND expires_at < now()", name);
	}

}
