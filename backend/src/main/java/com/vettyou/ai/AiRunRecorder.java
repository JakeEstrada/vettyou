package com.vettyou.ai;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import com.vettyou.auth.CurrentUser;

/** Persists call metadata. A failure here does not change the provider result. */
@Service
public class AiRunRecorder {

	private static final Logger log = LoggerFactory.getLogger(AiRunRecorder.class);

	private final AiRunRepository runs;

	private final CurrentUser currentUser;

	public AiRunRecorder(AiRunRepository runs, CurrentUser currentUser) {
		this.runs = runs;
		this.currentUser = currentUser;
	}

	public void record(AiObservation observation) {
		try {
			UUID userId = actor();
			if (userId == null) {
				return;
			}
			AiActor.Scope scope = AiActor.scope();
			boolean pinned = scope != null && userId.equals(scope.userId());
			runs.save(AiRun.record(userId, observation, pinned ? scope.postingId() : null,
					pinned ? scope.tailorRunId() : null, pinned ? scope.stage() : ""));
		}
		catch (RuntimeException ex) {
			log.warn("Could not record an AI run: {}", ex.getClass().getSimpleName());
		}
	}

	private UUID actor() {
		UUID pinned = AiActor.current();
		if (pinned != null) {
			return pinned;
		}
		var authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !(authentication.getPrincipal() instanceof UserDetails details)) {
			return null;
		}
		try {
			return currentUser.id(details);
		}
		catch (RuntimeException ex) {
			return null;
		}
	}

}
