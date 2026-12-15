package com.vettyou.auth;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vettyou.profile.Profile;
import com.vettyou.profile.ProfileRepository;

/** Operator list of accounts. The account id is the tenant id. Password hashes, phones, and resumes stay out. */
@Service
public class AccountDirectory {

	private final UserRepository users;

	private final ProfileRepository profiles;

	private final UserIdentityRepository identities;

	public AccountDirectory(UserRepository users, ProfileRepository profiles, UserIdentityRepository identities) {
		this.users = users;
		this.profiles = profiles;
		this.identities = identities;
	}

	@Transactional(readOnly = true)
	public Listing list() {
		Map<UUID, String> names = new HashMap<>();
		for (Profile profile : profiles.findAll()) {
			names.put(profile.getUserId(), profile.getDisplayName());
		}
		Map<UUID, List<String>> providers = new HashMap<>();
		for (UserIdentity identity : identities.findAll()) {
			providers.computeIfAbsent(identity.getUserId(), id -> new ArrayList<>()).add(identity.getProvider());
		}
		List<Account> accounts = users.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream().map(user -> {
			List<String> signedInWith = new ArrayList<>(providers.getOrDefault(user.getId(), List.of()));
			signedInWith.sort(Comparator.naturalOrder());
			return new Account(user.getId(), user.getEmail(), user.getCreatedAt(), nameOf(names.get(user.getId())),
					user.getPasswordHash() != null && !user.getPasswordHash().isBlank(), List.copyOf(signedInWith));
		}).toList();
		return new Listing(accounts);
	}

	private static String nameOf(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value;
	}

	public record Listing(List<Account> accounts) {
	}

	public record Account(UUID id, String email, Instant createdAt, String displayName, boolean hasPassword,
			List<String> providers) {
	}

}
