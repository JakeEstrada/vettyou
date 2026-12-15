package com.vettyou.worker;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vettyou.ai.AiUsage;
import com.vettyou.ai.AiUsageService;
import com.vettyou.auth.AccountDirectory;
import com.vettyou.common.NotFoundException;

/** Capacity readings for operator accounts listed in configuration. Other accounts get a not-found response. */
@RestController
@RequestMapping("/api/v1/ops")
public class OpsController {

	private final OpsAccess access;

	private final OpsService ops;

	private final AiUsageService usage;

	private final AccountDirectory directory;

	public OpsController(OpsAccess access, OpsService ops, AiUsageService usage, AccountDirectory directory) {
		this.access = access;
		this.ops = ops;
		this.usage = usage;
		this.directory = directory;
	}

	@GetMapping
	public OpsSnapshot snapshot(@AuthenticationPrincipal UserDetails principal) {
		if (principal == null || !access.allowed(principal.getUsername())) {
			throw new NotFoundException();
		}
		return ops.snapshot();
	}

	@GetMapping("/ai")
	public AiUsage ai(@AuthenticationPrincipal UserDetails principal) {
		if (principal == null || !access.allowed(principal.getUsername())) {
			throw new NotFoundException();
		}
		return usage.usage();
	}

	/** Every account on this server. The account id is the tenant id. No password, phone, resume, or mail. */
	@GetMapping("/accounts")
	public AccountDirectory.Listing accounts(@AuthenticationPrincipal UserDetails principal) {
		if (principal == null || !access.allowed(principal.getUsername())) {
			throw new NotFoundException();
		}
		return directory.list();
	}

}
