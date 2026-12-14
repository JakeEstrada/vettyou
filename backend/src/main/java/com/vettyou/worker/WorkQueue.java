package com.vettyou.worker;

import java.sql.Array;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Postgres queue. Claim locks one queued row with SKIP LOCKED. There is no Redis or broker. */
@Component
public class WorkQueue {

	private static final RowMapper<WorkItem> ITEM = (rs, row) -> new WorkItem(rs.getObject("id", UUID.class),
			rs.getObject("user_id", UUID.class), rs.getString("kind"), rs.getString("payload"), rs.getString("status"),
			rs.getInt("attempts"));

	private final JdbcTemplate jdbc;

	public WorkQueue(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Transactional
	public UUID enqueue(UUID userId, String kind, String payload, String idempotencyKey, int maxAttempts) {
		List<UUID> inserted = jdbc.query("""
				INSERT INTO work_items (id, user_id, kind, payload, idempotency_key, status, max_attempts)
				VALUES (?, ?, ?, ?, ?, 'queued', ?)
				ON CONFLICT (user_id, idempotency_key) DO UPDATE
				SET status = 'queued', payload = EXCLUDED.payload, attempts = 0, last_error = '',
				    locked_by = '', locked_until = NULL, not_before = NULL, updated_at = now()
				WHERE work_items.status IN ('done', 'dead', 'cancelled')
				RETURNING id
				""", (rs, row) -> rs.getObject(1, UUID.class), UUID.randomUUID(), userId, kind, payload, idempotencyKey,
				Math.max(1, maxAttempts));
		if (!inserted.isEmpty()) {
			return inserted.get(0);
		}
		return jdbc.queryForObject("SELECT id FROM work_items WHERE user_id = ? AND idempotency_key = ?", UUID.class,
				userId, idempotencyKey);
	}

	@Transactional
	public Optional<WorkItem> claim(String workerId) {
		return claim(workerId, null);
	}

	/**
	 * Claims one queued row. A null kind set claims any kind. An empty set claims nothing. An expired running lease is
	 * returned to the queue first, or marked dead when the attempt budget is already spent.
	 */
	@Transactional
	public Optional<WorkItem> claim(String workerId, Set<String> kinds) {
		if (kinds != null) {
			for (String kind : kinds) {
				if (!WorkKinds.KNOWN.contains(kind)) {
					throw new IllegalArgumentException("Unknown work kind");
				}
			}
		}
		reclaimExpired();
		if (kinds != null && kinds.isEmpty()) {
			return Optional.empty();
		}
		String filter = kinds == null ? "" : " AND kind = ANY (?)";
		String sql = """
				UPDATE work_items
				SET status = 'running', locked_by = ?, locked_until = now() + interval '2 minutes',
				    attempts = attempts + 1, started_at = now(), updated_at = now()
				WHERE id = (
				    SELECT id FROM work_items
				    WHERE status = 'queued'
				      AND attempts < max_attempts
				      AND (not_before IS NULL OR not_before <= now())
				""" + filter + """
				    ORDER BY priority DESC, created_at
				    FOR UPDATE SKIP LOCKED
				    LIMIT 1
				)
				RETURNING id, user_id, kind, payload, status, attempts
				""";
		List<WorkItem> claimed = jdbc.query(connection -> {
			PreparedStatement statement = connection.prepareStatement(sql);
			statement.setString(1, workerId);
			if (kinds != null) {
				Array array = connection.createArrayOf("text", kinds.toArray(String[]::new));
				statement.setArray(2, array);
			}
			return statement;
		}, ITEM);
		return claimed.stream().findFirst();
	}

	private void reclaimExpired() {
		jdbc.update("""
				UPDATE work_items
				SET status = CASE WHEN attempts >= max_attempts THEN 'dead' ELSE 'queued' END,
				    locked_by = '',
				    locked_until = NULL,
				    started_at = CASE WHEN attempts >= max_attempts THEN started_at ELSE NULL END,
				    finished_at = CASE WHEN attempts >= max_attempts THEN now() ELSE NULL END,
				    last_error = CASE WHEN attempts >= max_attempts THEN 'lease expired' ELSE last_error END,
				    not_before = NULL,
				    updated_at = now()
				WHERE status = 'running' AND locked_until IS NOT NULL AND locked_until < now()
				""");
	}

	@Transactional
	public void complete(UUID id) {
		jdbc.update("""
				UPDATE work_items
				SET status = 'done', locked_by = '', locked_until = NULL, finished_at = now(), updated_at = now()
				WHERE id = ? AND status = 'running'
				""", id);
	}

	@Transactional
	public void fail(UUID id, String error) {
		String message = error == null ? "" : error;
		if (message.length() > 500) {
			message = message.substring(0, 500);
		}
		jdbc.update("""
				UPDATE work_items
				SET status = CASE WHEN attempts >= max_attempts THEN 'dead' ELSE 'queued' END,
				    last_error = ?,
				    locked_by = '',
				    locked_until = NULL,
				    started_at = CASE WHEN attempts >= max_attempts THEN started_at ELSE NULL END,
				    finished_at = CASE WHEN attempts >= max_attempts THEN now() ELSE NULL END,
				    not_before = CASE WHEN attempts >= max_attempts THEN NULL ELSE now() + (attempts * interval '30 seconds') END,
				    updated_at = now()
				WHERE id = ? AND status = 'running'
				""", message, id);
	}

	public List<WorkItem> forUser(UUID userId) {
		return jdbc.query("""
				SELECT id, user_id, kind, payload, status, attempts
				FROM work_items
				WHERE user_id = ?
				ORDER BY created_at
				""", ITEM, userId);
	}

}
