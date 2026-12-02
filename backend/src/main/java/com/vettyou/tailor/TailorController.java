package com.vettyou.tailor;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.vettyou.auth.CurrentUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
public class TailorController {

	private final CurrentUser currentUser;

	private final TailorService tailoring;

	private final TailorWorker worker;

	public TailorController(CurrentUser currentUser, TailorService tailoring, TailorWorker worker) {
		this.currentUser = currentUser;
		this.tailoring = tailoring;
		this.worker = worker;
	}

	@PostMapping("/jobs/{postingId}/tailor-runs")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public TailorRunResponse start(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID postingId) {
		TailorRunResponse run = tailoring.start(currentUser.id(principal), postingId);
		worker.match(run.id());
		return run;
	}

	@GetMapping("/tailor-runs/{id}")
	public TailorRunResponse get(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID id) {
		return tailoring.get(currentUser.id(principal), id);
	}

	@PostMapping("/tailor-runs/{id}/drafts")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public TailorRunResponse write(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID id) {
		TailorRunResponse run = tailoring.beginWriting(currentUser.id(principal), id);
		worker.write(run.id());
		return run;
	}

	@PutMapping("/tailor-runs/{id}/drafts")
	public TailorRunResponse edit(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID id,
			@Valid @RequestBody DraftEditRequest request) {
		return tailoring.edit(currentUser.id(principal), id, request);
	}

	@PostMapping("/tailor-runs/{id}/drafts/{version}/review")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public TailorRunResponse review(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID id,
			@PathVariable int version) {
		TailorRunResponse run = tailoring.beginReview(currentUser.id(principal), id, version);
		worker.review(run.id(), version);
		return run;
	}

}
