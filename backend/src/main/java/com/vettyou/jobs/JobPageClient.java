package com.vettyou.jobs;

import java.net.URI;

interface JobPageClient {

	FetchedPage get(URI uri);

	record FetchedPage(int status, URI finalUri, String contentType, String body) {
	}

}
