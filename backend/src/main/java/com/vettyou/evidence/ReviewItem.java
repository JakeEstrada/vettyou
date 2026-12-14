package com.vettyou.evidence;

import java.util.UUID;

/** One candidate waiting for this account. {@code source} is {@code claim} or {@code knowledge}. */
public record ReviewItem(String source, UUID id, String label, String text, String detail) {
}
