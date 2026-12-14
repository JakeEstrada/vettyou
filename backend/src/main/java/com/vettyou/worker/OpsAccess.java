package com.vettyou.worker;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Emails allowed to open the capacity view. Empty means nobody. Addresses are not written into the product. */
@Component
public class OpsAccess {

	private final Set<String> viewers;

	public OpsAccess(@Value("${vettyou.ops.viewers:}") String viewers) {
		this.viewers = Arrays.stream(viewers.split(","))
			.map(value -> value.trim().toLowerCase(Locale.ROOT))
			.filter(value -> !value.isEmpty())
			.collect(Collectors.toUnmodifiableSet());
	}

	public boolean allowed(String email) {
		if (email == null || email.isBlank()) {
			return false;
		}
		return viewers.contains(email.trim().toLowerCase(Locale.ROOT));
	}

}
