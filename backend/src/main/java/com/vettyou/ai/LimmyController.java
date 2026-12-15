package com.vettyou.ai;

import com.vettyou.auth.CurrentUser;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/limmy")
public class LimmyController {

	private final LimmyChat limmy;

	private final CurrentUser currentUser;

	public LimmyController(LimmyChat limmy, CurrentUser currentUser) {
		this.limmy = limmy;
		this.currentUser = currentUser;
	}

	@PostMapping("/chat")
	public LimmyChat.LimmyReply chat(@AuthenticationPrincipal UserDetails principal, @Valid @RequestBody LimmyChatRequest request) {
		if (principal == null || principal.getUsername() == null || principal.getUsername().isBlank()) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required");
		}
		return limmy.chat(currentUser.id(principal), principal.getUsername(), request);
	}

}
