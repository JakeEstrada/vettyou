package com.vettyou.ai;

import java.time.Instant;
import java.util.UUID;

public record LimmyMessageResponse(UUID id, String from, String text, Instant createdAt) {

	static LimmyMessageResponse from(LimmyMessage message) {
		return new LimmyMessageResponse(message.getId(), message.getFromRole(), message.getBody(),
				message.getCreatedAt());
	}

}
