package com.vettyou.worker;

import java.util.Set;

/**
 * Kinds stored on {@code work_items}. {@link #EXECUTABLE} kinds have a handler. The others are reserved so a later
 * container can claim them without taking resume or document rows.
 */
public final class WorkKinds {

	public static final String JOB_READ = "job-read";

	public static final String TAILOR_MATCH = "tailor-match";

	public static final String TAILOR_WRITE = "tailor-write";

	public static final String TAILOR_REVIEW = "tailor-review";

	public static final String EMBED = "embed";

	public static final String MAIL_SYNC = "mail-sync";

	public static final String ANALYTICS = "analytics";

	public static final String EVAL = "eval";

	public static final Set<String> RESUME = Set.of(TAILOR_MATCH, TAILOR_WRITE, TAILOR_REVIEW);

	public static final Set<String> DOCUMENTS = Set.of(JOB_READ);

	public static final Set<String> EMBEDDING_KINDS = Set.of(EMBED);

	public static final Set<String> MAIL_KINDS = Set.of(MAIL_SYNC);

	public static final Set<String> ANALYTICS_KINDS = Set.of(ANALYTICS);

	public static final Set<String> EVAL_KINDS = Set.of(EVAL);

	/** Handlers exist today. A generic worker claims only these. */
	public static final Set<String> EXECUTABLE = Set.of(JOB_READ, TAILOR_MATCH, TAILOR_WRITE, TAILOR_REVIEW);

	public static final Set<String> KNOWN = Set.of(JOB_READ, TAILOR_MATCH, TAILOR_WRITE, TAILOR_REVIEW, EMBED, MAIL_SYNC,
			ANALYTICS, EVAL);

	private WorkKinds() {
	}

}
