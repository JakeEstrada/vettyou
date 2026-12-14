package com.vettyou.tailor;

import java.util.Set;

import com.vettyou.matching.SourceLine;

/**
 * Extra limits on which of this account's lines may be retrieved. Empty sets mean no extra limit. The owner check
 * still happens in the query. A filter never pulls in another account.
 */
public record RetrievalFilter(Set<String> kinds, Set<String> settings) {

	public static final RetrievalFilter ALL = new RetrievalFilter(Set.of(), Set.of());

	public RetrievalFilter {
		kinds = kinds == null ? Set.of() : Set.copyOf(kinds);
		settings = settings == null ? Set.of() : Set.copyOf(settings);
	}

	public boolean allows(SourceLine line) {
		if (line == null) {
			return false;
		}
		if (!kinds.isEmpty() && !kinds.contains(line.kind())) {
			return false;
		}
		return settings.isEmpty() || settings.contains(line.setting());
	}

}
