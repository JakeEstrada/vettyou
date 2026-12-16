package com.vettyou.ai;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LimmyChatRequest(
		@NotBlank(message = "Say something") @Size(max = 1000, message = "Keep it under 1000 characters") String message,
		@Size(max = 8, message = "Send only the latest turns") List<@Valid Turn> earlier, UUID threadId) {

	public LimmyChatRequest {
		if (earlier == null) {
			earlier = List.of();
		}
	}

	public record Turn(
			@NotBlank @Pattern(regexp = "you|limmy", message = "A turn is from you or Limmy") String from,
			@NotBlank @Size(max = 1000) String text) {
	}

}
