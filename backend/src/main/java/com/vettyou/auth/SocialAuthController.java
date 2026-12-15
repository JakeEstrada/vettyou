package com.vettyou.auth;

import java.io.IOException;
import java.util.Locale;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/v1/auth")
public class SocialAuthController {

	private final SocialClients clients;

	private final FrontendOrigin origin;

	public SocialAuthController(SocialClients clients, FrontendOrigin origin) {
		this.clients = clients;
		this.origin = origin;
	}

	@GetMapping("/providers")
	public ProvidersResponse providers() {
		return new ProvidersResponse(clients.ids());
	}

	@GetMapping("/social/{provider}")
	public void start(@PathVariable String provider, HttpServletResponse response) throws IOException {
		String id = provider == null ? "" : provider.toLowerCase(Locale.ROOT);
		if (!clients.enabled(id)) {
			response.sendRedirect(origin.loginError("unavailable"));
			return;
		}
		response.sendRedirect("/api/v1/auth/oauth/" + id);
	}

}
