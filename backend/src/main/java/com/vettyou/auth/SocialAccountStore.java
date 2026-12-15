package com.vettyou.auth;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates or joins an account from a provider subject. The provider token never reaches this class. */
@Service
class SocialAccountStore {

	private static final Set<String> PROVIDERS = Set.of("google", "github", "linkedin");

	private final UserRepository users;

	private final UserIdentityRepository identities;

	SocialAccountStore(UserRepository users, UserIdentityRepository identities) {
		this.users = users;
		this.identities = identities;
	}

	@Transactional
	public UserAccount link(String provider, String subject, String email, boolean emailVerified) {
		String providerId = requireProvider(provider);
		String subjectId = requireSubject(subject);
		Optional<UserIdentity> linked = identities.findByProviderAndProviderSubject(providerId, subjectId);
		if (linked.isPresent()) {
			return users.findById(linked.get().getUserId())
				.orElseThrow(() -> new IllegalStateException("Identity has no account"));
		}
		String normalized = requireEmail(email, emailVerified);
		UserAccount account = users.findByEmail(normalized)
			.orElseGet(() -> users.saveAndFlush(UserAccount.createExternal(normalized)));
		identities.saveAndFlush(UserIdentity.create(account.getId(), providerId, subjectId));
		return account;
	}

	@Transactional(readOnly = true)
	public Optional<UserAccount> find(String provider, String subject) {
		return identities.findByProviderAndProviderSubject(requireProvider(provider), requireSubject(subject))
			.flatMap(identity -> users.findById(identity.getUserId()));
	}

	private static String requireProvider(String provider) {
		if (provider == null) {
			throw new IllegalArgumentException("Unknown sign-in provider");
		}
		String id = provider.toLowerCase(Locale.ROOT);
		if (!PROVIDERS.contains(id)) {
			throw new IllegalArgumentException("Unknown sign-in provider");
		}
		return id;
	}

	private static String requireSubject(String subject) {
		if (subject == null) {
			throw new IllegalArgumentException("Missing provider account id");
		}
		String trimmed = subject.trim();
		if (trimmed.isEmpty() || trimmed.length() > 255) {
			throw new IllegalArgumentException("Missing provider account id");
		}
		return trimmed;
	}

	private static String requireEmail(String email, boolean emailVerified) {
		if (!emailVerified || email == null) {
			throw new SocialEmailRequired();
		}
		String normalized = AuthService.normalize(email);
		if (normalized.length() > 320 || normalized.indexOf('@') < 1 || normalized.contains(" ")) {
			throw new SocialEmailRequired();
		}
		return normalized;
	}

}
