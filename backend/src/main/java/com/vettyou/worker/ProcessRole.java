package com.vettyou.worker;

import java.util.Locale;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * One image, one role. {@code all} is the single Render process. {@code api} only enqueues. Polling roles claim a
 * fixed set of queue kinds and can run as separate containers later.
 */
@Component
public class ProcessRole {

	private static final Logger log = LoggerFactory.getLogger(ProcessRole.class);

	private static final Set<String> POLLING = Set.of("worker", "resume", "embeddings", "documents", "mail",
			"analytics", "eval");

	private final String role;

	public ProcessRole(@Value("${vettyou.process.role:all}") String role) {
		String normalized = normalize(role);
		if (!known(normalized)) {
			log.warn("Unknown VETTYOU_ROLE '{}', using all", role);
			normalized = "all";
		}
		this.role = normalized;
	}

	public static String normalize(String role) {
		return role == null ? "all" : role.strip().toLowerCase(Locale.ROOT);
	}

	/** True when this process should start the queue poller. */
	public static boolean polls(String role) {
		return POLLING.contains(normalize(role));
	}

	private static boolean known(String normalized) {
		return "all".equals(normalized) || "api".equals(normalized) || POLLING.contains(normalized);
	}

	public String role() {
		return role;
	}

	public boolean inline() {
		return "all".equals(role);
	}

	public boolean enqueues() {
		return "api".equals(role);
	}

	public boolean polls() {
		return POLLING.contains(role);
	}

	/** Kinds this process may claim. Empty for {@code all} and {@code api}. */
	public Set<String> kinds() {
		return switch (role) {
			case "worker" -> WorkKinds.EXECUTABLE;
			case "resume" -> WorkKinds.RESUME;
			case "documents" -> WorkKinds.DOCUMENTS;
			case "embeddings" -> WorkKinds.EMBEDDING_KINDS;
			case "mail" -> WorkKinds.MAIL_KINDS;
			case "analytics" -> WorkKinds.ANALYTICS_KINDS;
			case "eval" -> WorkKinds.EVAL_KINDS;
			default -> Set.of();
		};
	}

}
