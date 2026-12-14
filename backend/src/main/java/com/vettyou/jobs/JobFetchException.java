package com.vettyou.jobs;

/** A fetch stopped before any posting text was saved. The message is safe to show. */
class JobFetchException extends RuntimeException {

	JobFetchException(String message) {
		super(message);
	}

}
