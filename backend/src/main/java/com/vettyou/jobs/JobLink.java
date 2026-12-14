package com.vettyou.jobs;

import java.net.URI;

/** One https job address after tracking parameters are removed. */
record JobLink(URI uri, String canonical, String provider, String externalJobId, URI retrievalUri, boolean restricted) {

	String sourceUrl() {
		return canonical;
	}

}
