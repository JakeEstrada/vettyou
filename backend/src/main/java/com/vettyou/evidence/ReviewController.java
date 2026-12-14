package com.vettyou.evidence;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vettyou.auth.CurrentUser;

@RestController
@RequestMapping("/api/v1/review")
public class ReviewController {

	private final CurrentUser currentUser;

	private final ReviewService review;

	public ReviewController(CurrentUser currentUser, ReviewService review) {
		this.currentUser = currentUser;
		this.review = review;
	}

	@GetMapping
	public List<ReviewItem> pending(@AuthenticationPrincipal UserDetails principal) {
		return review.pending(currentUser.id(principal));
	}

}
