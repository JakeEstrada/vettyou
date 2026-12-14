package com.vettyou.worker;

import java.util.UUID;

import org.springframework.stereotype.Component;

/** Stable id for this process. Heartbeats use it. It is not an account id. */
@Component
public class ProcessIdentity {

	private final String instanceId = UUID.randomUUID().toString();

	private final ProcessRole role;

	public ProcessIdentity(ProcessRole role) {
		this.role = role;
	}

	public String instanceId() {
		return instanceId;
	}

	public String role() {
		return role.role();
	}

}
