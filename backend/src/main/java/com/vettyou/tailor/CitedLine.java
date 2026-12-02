package com.vettyou.tailor;

/** A saved line the matcher cited. {@code text} is that line, not a paraphrase. */
public record CitedLine(String sourceId, String text) {
}
