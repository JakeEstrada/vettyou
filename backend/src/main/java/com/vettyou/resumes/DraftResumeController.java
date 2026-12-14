package com.vettyou.resumes;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.vettyou.auth.CurrentUser;

/** Prints a reviewed AI draft as the next tailored resume version. Rendering is local; no model is called. */
@RestController
public class DraftResumeController {

	private final CurrentUser currentUser;

	private final TailoredResumeService resumes;

	public DraftResumeController(CurrentUser currentUser, TailoredResumeService resumes) {
		this.currentUser = currentUser;
		this.resumes = resumes;
	}

	@PostMapping("/api/v1/tailor-runs/{runId}/drafts/{version}/resume")
	@ResponseStatus(HttpStatus.CREATED)
	public TailoredResumeResponse print(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID runId,
			@PathVariable int version) {
		return resumes.buildFromDraft(currentUser.id(principal), runId, version);
	}

}
