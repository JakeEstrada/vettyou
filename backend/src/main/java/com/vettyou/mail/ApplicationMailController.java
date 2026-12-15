package com.vettyou.mail;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vettyou.auth.CurrentUser;

@RestController
@RequestMapping("/api/v1/applications/{applicationId}/mail")
public class ApplicationMailController {

	private final CurrentUser currentUser;

	private final MailInboxService inbox;

	public ApplicationMailController(CurrentUser currentUser, MailInboxService inbox) {
		this.currentUser = currentUser;
		this.inbox = inbox;
	}

	@GetMapping
	public ApplicationMailResponse list(@AuthenticationPrincipal UserDetails principal,
			@PathVariable UUID applicationId) {
		return inbox.forApplication(currentUser.id(principal), applicationId);
	}

}
