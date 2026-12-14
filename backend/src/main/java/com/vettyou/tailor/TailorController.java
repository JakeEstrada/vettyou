package com.vettyou.tailor;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import com.vettyou.jobs.JobService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
public class TailorController {

	private final CurrentUser currentUser;

	private final TailorService tailoring;

	private final TailorWorker worker;

	private final JobService jobs;

	public TailorController(CurrentUser currentUser, TailorService tailoring, TailorWorker worker, JobService jobs) {
		this.currentUser = currentUser;
		this.tailoring = tailoring;
		this.worker = worker;
		this.jobs = jobs;
	}

	@PostMapping("/jobs/{postingId}/tailor-runs")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public TailorRunResponse start(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID postingId) {
		TailorService.Started started = tailoring.start(currentUser.id(principal), postingId);
		if (started.started()) {
			worker.match(started.run().id());
		}
		return started.run();
	}

	/** The newest run for the posting; 204 when there is none. */
	@GetMapping("/jobs/{postingId}/tailor-runs/latest")
	public ResponseEntity<TailorRunResponse> latest(@AuthenticationPrincipal UserDetails principal,
			@PathVariable UUID postingId) {
		UUID userId = currentUser.id(principal);
		jobs.requireOwned(userId, postingId);
		return tailoring.latest(userId, postingId).map(ResponseEntity::ok)
			.orElseGet(() -> ResponseEntity.noContent().build());
	}

	@GetMapping("/tailor-runs/{id}")
	public TailorRunResponse get(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID id) {
		return tailoring.get(currentUser.id(principal), id);
	}

	@PostMapping("/tailor-runs/{id}/cancel")
	public TailorRunResponse cancel(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID id) {
		return tailoring.cancel(currentUser.id(principal), id);
	}

	@PostMapping("/tailor-runs/{id}/retry")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public TailorRunResponse retry(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID id) {
		TailorService.Started started = tailoring.retry(currentUser.id(principal), id);
		if (started.started()) {
			worker.match(started.run().id());
		}
		return started.run();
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
