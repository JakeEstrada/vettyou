package com.vettyou.ai;

import java.util.UUID;

/**
 * The account a background job is working for, and the generation and stage a model call belongs to. Request threads
 * use the security context for the account instead.
 */
public final class AiActor {

	private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();

	private AiActor() {
	}

	/** {@code postingId} and {@code tailorRunId} may be null. {@code stage} names the step, never the prompt. */
	public record Scope(UUID userId, UUID postingId, UUID tailorRunId, String stage) {
	}

	public static void set(UUID userId) {
		CURRENT.set(new Scope(userId, null, null, ""));
	}

	public static void clear() {
		CURRENT.remove();
	}

	/** Pins the scope until the returned handle is closed, then restores whatever was pinned before. */
	public static Pinned pin(UUID userId, UUID postingId, UUID tailorRunId, String stage) {
		Scope previous = CURRENT.get();
		CURRENT.set(new Scope(userId, postingId, tailorRunId, stage == null ? "" : stage));
		return () -> {
			if (previous == null) {
				CURRENT.remove();
			}
			else {
				CURRENT.set(previous);
			}
		};
	}

	static Scope scope() {
		return CURRENT.get();
	}

	static UUID current() {
		Scope scope = CURRENT.get();
		return scope == null ? null : scope.userId();
	}

	@FunctionalInterface
	public interface Pinned extends AutoCloseable {

		@Override
		void close();

	}

}
