package com.vettyou.tailor;

import java.util.List;

/**
 * One review finding. {@code kind} is unsupported, overstated, omitted, or gap. A gap means the records do not contain
 * the experience, so it is not sent back to the writer.
 */
public record Finding(String id, String kind, String bulletId, String requirementId, List<String> sourceIds,
		String correction) {
}
