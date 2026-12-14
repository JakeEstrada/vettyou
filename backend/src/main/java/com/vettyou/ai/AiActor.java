package com.vettyou.ai;

import java.util.UUID;

/** The account a background job is working for. Request threads use the security context instead. */
public final class AiActor {

	private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

	private AiActor() {
	}

	public static void set(UUID userId) {
		CURRENT.set(userId);
	}

	public static void clear() {
		CURRENT.remove();
	}

	static UUID current() {
		return CURRENT.get();
	}

}
