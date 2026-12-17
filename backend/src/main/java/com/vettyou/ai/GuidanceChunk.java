package com.vettyou.ai;

import java.util.UUID;

/** One curated public-guidance excerpt. Not evidence about any account. */
public record GuidanceChunk(UUID id, String chunkKey, String topic, String title, String channel, String url,
		String quote, String sourceNote) {
}
