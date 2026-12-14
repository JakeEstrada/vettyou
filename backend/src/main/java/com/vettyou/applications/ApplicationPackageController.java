package com.vettyou.applications;

import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.vettyou.auth.CurrentUser;

@RestController
@RequestMapping("/api/v1/jobs/{postingId}")
public class ApplicationPackageController {

	private final CurrentUser currentUser;

	private final ApplicationPackageService packages;

	public ApplicationPackageController(CurrentUser currentUser, ApplicationPackageService packages) {
		this.currentUser = currentUser;
		this.packages = packages;
	}

	@GetMapping("/package")
	public ApplicationPackage get(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID postingId,
			@RequestParam(required = false) UUID resume) {
		return packages.get(currentUser.id(principal), postingId, resume);
	}

	@GetMapping(value = "/package/missing.md", produces = "text/markdown;charset=UTF-8")
	public ResponseEntity<String> missing(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID postingId) {
		return ResponseEntity.ok()
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.attachment().filename("Missing_Qualifications.md").build().toString())
			.body(packages.missingMarkdown(currentUser.id(principal), postingId));
	}

	@GetMapping("/package.zip")
	public ResponseEntity<byte[]> zip(@AuthenticationPrincipal UserDetails principal, @PathVariable UUID postingId,
			@RequestParam(required = false) UUID resume) {
		ApplicationPackageService.PackageFile file = packages.zip(currentUser.id(principal), postingId, resume);
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(file.contentType()))
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.attachment().filename(file.name()).build().toString())
			.body(file.content());
	}

}
