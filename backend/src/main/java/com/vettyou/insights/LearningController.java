package com.vettyou.insights;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vettyou.auth.CurrentUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/learning")
public class LearningController {

	private final CurrentUser currentUser;

	private final LearningService learning;

	public LearningController(CurrentUser currentUser, LearningService learning) {
		this.currentUser = currentUser;
		this.learning = learning;
	}

	@GetMapping
	public LearningBoard board(@AuthenticationPrincipal UserDetails principal) {
		return learning.board(currentUser.id(principal));
	}

	@PutMapping
	public LearningGapResponse mark(@AuthenticationPrincipal UserDetails principal,
			@Valid @RequestBody LearningMarkRequest request) {
		return learning.mark(currentUser.id(principal), request);
	}

}
