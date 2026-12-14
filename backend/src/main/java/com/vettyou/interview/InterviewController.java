package com.vettyou.interview;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vettyou.auth.CurrentUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/jobs/{postingId}/interview")
public class InterviewController {

	private final CurrentUser currentUser;

	private final InterviewService interviews;

	public InterviewController(CurrentUser currentUser, InterviewService interviews) {
		this.currentUser = currentUser;
		this.interviews = interviews;
	}

	@GetMapping
	public List<InterviewQuestionResponse> list(@AuthenticationPrincipal UserDetails principal,
			@PathVariable UUID postingId) {
		return interviews.list(currentUser.id(principal), postingId);
	}

	@PostMapping
	public List<InterviewQuestionResponse> open(@AuthenticationPrincipal UserDetails principal,
			@PathVariable UUID postingId) {
		return interviews.open(currentUser.id(principal), postingId);
	}

	@PostMapping("/{questionId}/answers")
	public InterviewQuestionResponse answer(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID postingId,
			@PathVariable UUID questionId, @Valid @RequestBody InterviewAnswerRequest request) {
		return interviews.answer(currentUser.id(principal), postingId, questionId, request);
	}

	@PostMapping("/{questionId}/dismissal")
	public InterviewQuestionResponse dismiss(@AuthenticationPrincipal UserDetails principal,
			@PathVariable UUID postingId, @PathVariable UUID questionId) {
		return interviews.dismiss(currentUser.id(principal), postingId, questionId);
	}

}
