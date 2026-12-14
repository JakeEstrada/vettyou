package com.vettyou.worker;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/** Starts the poller only for a known polling role. An unknown role stays a single process and does not poll. */
public class PollingRoleCondition implements Condition {

	@Override
	public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
		String role = context.getEnvironment().getProperty("vettyou.process.role", "all");
		return ProcessRole.polls(role);
	}

}
