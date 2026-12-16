package com.vettyou.ai;

import java.util.List;
import java.util.UUID;

import com.vettyou.auth.CurrentUser;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/limmy")
public class LimmyController {

	private final LimmyChat limmy;

	private final LimmyConversations conversations;

	private final CurrentUser currentUser;

	public LimmyController(LimmyChat limmy, LimmyConversations conversations, CurrentUser currentUser) {
		this.limmy = limmy;
		this.conversations = conversations;
		this.currentUser = currentUser;
	}

	@GetMapping("/projects")
	public List<LimmyProjectResponse> projects(@AuthenticationPrincipal UserDetails principal) {
		return conversations.listProjects(requireUser(principal));
	}

	@PostMapping("/projects")
	@ResponseStatus(HttpStatus.CREATED)
	public LimmyProjectResponse createProject(@AuthenticationPrincipal UserDetails principal,
			@Valid @RequestBody CreateLimmyProjectRequest request) {
		return conversations.createProject(requireUser(principal), request.name());
	}

	@GetMapping("/threads")
	public List<LimmyThreadSummaryResponse> threads(@AuthenticationPrincipal UserDetails principal,
			@RequestParam(required = false) UUID projectId) {
		return conversations.listThreads(requireUser(principal), projectId);
	}

	@PostMapping("/threads")
	@ResponseStatus(HttpStatus.CREATED)
	public LimmyThreadSummaryResponse createThread(@AuthenticationPrincipal UserDetails principal,
			@Valid @RequestBody CreateLimmyThreadRequest request) {
		return conversations.createThread(requireUser(principal), request);
	}

	@GetMapping("/threads/{threadId}")
	public LimmyThreadDetailResponse thread(@AuthenticationPrincipal UserDetails principal,
			@PathVariable UUID threadId) {
		return conversations.getThread(requireUser(principal), threadId);
	}

	@DeleteMapping("/threads/{threadId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteThread(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID threadId) {
		conversations.deleteThread(requireUser(principal), threadId);
	}

	@PostMapping("/chat")
	public LimmyChat.LimmyReply chat(@AuthenticationPrincipal UserDetails principal,
			@Valid @RequestBody LimmyChatRequest request) {
		UUID userId = requireUser(principal);
		return limmy.chat(userId, principal.getUsername(), request);
	}

	private UUID requireUser(UserDetails principal) {
		if (principal == null || principal.getUsername() == null || principal.getUsername().isBlank()) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required");
		}
		return currentUser.id(principal);
	}

}
