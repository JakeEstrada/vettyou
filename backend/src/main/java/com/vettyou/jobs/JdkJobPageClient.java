package com.vettyou.jobs;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.springframework.stereotype.Component;

/** One public GET. Redirects are checked again. The body stops at 1 MB. */
@Component
public class JdkJobPageClient implements JobPageClient {

	static final int MAX_BYTES = 1_000_000;

	static final int MAX_HOPS = 3;

	private final HttpClient http = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NEVER)
		.connectTimeout(Duration.ofSeconds(5))
		.build();

	private final JobUrlPolicy policy;

	public JdkJobPageClient(JobUrlPolicy policy) {
		this.policy = policy;
	}

	@Override
	public FetchedPage get(URI uri) {
		return get(uri, 0);
	}

	private FetchedPage get(URI uri, int hops) {
		policy.requirePublic(uri);
		HttpRequest request = HttpRequest.newBuilder(uri)
			.timeout(Duration.ofSeconds(8))
			.header("Accept", "application/json, text/html;q=0.8, */*;q=0.1")
			.header("User-Agent", "VettyouJobReader/1.0")
			.GET()
			.build();
		HttpResponse<InputStream> response;
		try {
			response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new JobFetchException("The posting could not be retrieved.");
		}
		catch (IOException ex) {
			throw new JobFetchException("The posting could not be retrieved.");
		}
		try (InputStream body = response.body()) {
			if (response.statusCode() >= 300 && response.statusCode() < 400) {
				if (hops >= MAX_HOPS) {
					throw new JobFetchException("The posting redirected too many times.");
				}
				String location = response.headers().firstValue("location").orElse("");
				if (location.isBlank()) {
					throw new JobFetchException("The posting could not be retrieved.");
				}
				URI next = uri.resolve(location);
				if (!"https".equalsIgnoreCase(next.getScheme())) {
					throw new JobFetchException("The posting could not be retrieved.");
				}
				return get(next, hops + 1);
			}
			byte[] bytes = body.readNBytes(MAX_BYTES + 1);
			if (bytes.length > MAX_BYTES) {
				throw new JobFetchException("The page was too large.");
			}
			String type = response.headers().firstValue("content-type").orElse("");
			return new FetchedPage(response.statusCode(), uri, type, new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
		}
		catch (IOException ex) {
			throw new JobFetchException("The posting could not be retrieved.");
		}
	}

}
