package com.vettyou.knowledge;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vettyou.auth.CurrentUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/knowledge")
public class KnowledgeController {

	private final CurrentUser currentUser;

	private final KnowledgeService knowledge;

	public KnowledgeController(CurrentUser currentUser, KnowledgeService knowledge) {
		this.currentUser = currentUser;
		this.knowledge = knowledge;
	}

	@GetMapping
	public List<KnowledgeResponse> list(@AuthenticationPrincipal UserDetails principal) {
		return knowledge.list(currentUser.id(principal));
	}

	@PostMapping
	public ResponseEntity<KnowledgeResponse> create(@AuthenticationPrincipal UserDetails principal,
			@Valid @RequestBody KnowledgeRequest request) {
		return ResponseEntity.status(201).body(knowledge.create(currentUser.id(principal), request));
	}

	@PutMapping("/{id}")
	public KnowledgeResponse update(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID id,
			@Valid @RequestBody KnowledgeRequest request) {
		return knowledge.update(currentUser.id(principal), id, request);
	}

	@PostMapping("/{id}/decision")
	public KnowledgeResponse decide(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID id,
			@Valid @RequestBody KnowledgeDecisionRequest request) {
		return knowledge.decide(currentUser.id(principal), id, request.decision());
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID id) {
		knowledge.delete(currentUser.id(principal), id);
		return ResponseEntity.noContent().build();
	}

}
