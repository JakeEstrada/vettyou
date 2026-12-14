package com.vettyou.jobs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.InetAddress;
import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.vettyou.common.InvalidFieldsException;

import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class JobUrlTest {

	private static final String NURSE = """
			{"title":"Registered Nurse","location":{"name":"Seaside, OR"},
			 "content":"<p>Provide wound care on a medical unit.</p><ul><li>Current RN license</li><li>Two years of medical-surgical nursing</li></ul>"}
			""";

	private static final String WELDER_PAGE = """
			<html><head><script type="application/ld+json">
			{"@type":"JobPosting","title":"Welder","hiringOrganization":{"name":"Harbor Metals"},
			 "jobLocation":{"address":{"addressLocality":"Astoria","addressRegion":"OR"}},
			 "employmentType":"FULL_TIME",
			 "baseSalary":{"currency":"USD","value":{"minValue":28,"maxValue":36,"unitText":"HOUR"}},
			 "description":"<p>Weld steel frames in a fabrication shop. Read drawings and keep a weld log for every joint.</p>"}
			</script></head><body><nav>Sign in</nav></body></html>
			""";

	private final JsonMapper json = new JsonMapper();

	@Mock
	private JobPageClient pages;

	@Test
	void stripsTrackingAndKeepsTheGreenhouseId() {
		JobLink link = JobUrls.parse(
				"https://boards.greenhouse.io/county/jobs/401/?utm_source=board&gh_src=abc#apply");
		assertThat(link.canonical()).isEqualTo("https://boards.greenhouse.io/county/jobs/401");
		assertThat(link.provider()).isEqualTo(JobUrls.GREENHOUSE);
		assertThat(link.externalJobId()).isEqualTo("county:401");
		assertThat(link.retrievalUri())
			.isEqualTo(URI.create("https://boards-api.greenhouse.io/v1/boards/county/jobs/401?content=true"));
		assertThat(link.restricted()).isFalse();
	}

	@Test
	void refusesPrivateAndRestrictedAddressesBeforeAFetch() {
		assertThatThrownBy(() -> JobUrls.parse("http://boards.greenhouse.io/county/jobs/401"))
			.isInstanceOf(InvalidFieldsException.class);
		assertThatThrownBy(() -> JobUrls.parse("https://127.0.0.1/jobs/1")).isInstanceOf(InvalidFieldsException.class);
		assertThatThrownBy(() -> JobUrls.parse("https://169.254.169.254/latest")).isInstanceOf(InvalidFieldsException.class);
		assertThatThrownBy(() -> JobUrls.parse("https://10.1.2.3/job")).isInstanceOf(InvalidFieldsException.class);
		JobLink linkedin = JobUrls.parse("https://www.linkedin.com/jobs/view/123?trk=public");
		assertThat(linkedin.restricted()).isTrue();
		assertThat(linkedin.canonical()).doesNotContain("trk");
		assertThat(JobUrls.parse("https://www.indeed.com/viewjob?jk=abc").provider()).isEqualTo(JobUrls.INDEED);
		assertThat(JobUrls.parse("https://county.wd5.myworkdayjobs.com/en-US/job/Nurse").provider())
			.isEqualTo(JobUrls.WORKDAY);
	}

	@Test
	void refusesANameThatResolvesToAPrivateAddress() throws Exception {
		JobUrlPolicy policy = new JobUrlPolicy(host -> List.of(InetAddress.getByName("127.0.0.1")));
		assertThatThrownBy(() -> policy.requirePublic(URI.create("https://jobs.example/nursing")))
			.isInstanceOf(InvalidFieldsException.class);
	}

	@Test
	void readsGreenhouseTextAndDropsTheMarkup() throws Exception {
		JobUrlFetcher fetcher = fetcher(page(200, "https://boards-api.greenhouse.io/v1/boards/county/jobs/401", NURSE));
		JobUrlFetcher.Retrieval retrieval = fetcher
			.retrieve(JobUrls.parse("https://boards.greenhouse.io/county/jobs/401"));
		assertThat(retrieval.paste()).isFalse();
		assertThat(retrieval.method()).isEqualTo("greenhouse");
		assertThat(retrieval.body()).contains("Title: Registered Nurse", "Location: Seaside, OR", "Current RN license")
			.doesNotContain("<p>", "<li>");
	}

	@Test
	void readsJsonLdAndIgnoresTheNavigation() {
		AtomicReference<URI> called = new AtomicReference<>();
		JobUrlFetcher fetcher = new JobUrlFetcher(uri -> {
			called.set(uri);
			return new JobPageClient.FetchedPage(200, uri, "text/html", WELDER_PAGE);
		}, publicNames(), json);
		JobUrlFetcher.Retrieval retrieval = fetcher.retrieve(JobUrls.parse("https://jobs.harbor.example/welder"));
		assertThat(called.get()).isEqualTo(URI.create("https://jobs.harbor.example/welder"));
		assertThat(retrieval.body()).contains("Title: Welder", "Company: Harbor Metals", "Astoria, OR",
				"Employment type: FULL_TIME", "USD 28–36 HOUR", "Weld steel frames").doesNotContain("Sign in");
	}

	@Test
	void asksForAPasteWhenThePageHasNoJobPosting() {
		JobUrlFetcher fetcher = fetcher(page(200, "https://jobs.example/open", "<html><body>Careers home</body></html>"));
		JobUrlFetcher.Retrieval retrieval = fetcher.retrieve(JobUrls.parse("https://jobs.example/open"));
		assertThat(retrieval.paste()).isTrue();
		assertThat(retrieval.message()).contains("Paste the job description");
		assertThat(retrieval.body()).isEmpty();
	}

	@Test
	void doesNotFetchLinkedInIndeedOrWorkday() {
		JobUrlFetcher fetcher = new JobUrlFetcher(pages, publicNames(), json);
		for (String url : List.of("https://www.linkedin.com/jobs/view/9", "https://www.indeed.com/viewjob?jk=1",
				"https://county.wd1.myworkdayjobs.com/job/1")) {
			JobUrlFetcher.Retrieval retrieval = fetcher.retrieve(JobUrls.parse(url));
			assertThat(retrieval.paste()).isTrue();
		}
		verify(pages, never()).get(any());
	}

	@Test
	void structuredMarkdownKeepsQuotesAndOmitsMissingPay() {
		String body = """
				Title: Welder
				Company: Harbor Metals
				Location: Astoria, OR

				Weld steel frames in a fabrication shop.

				Travel up to 10 percent.
				""";
		String markdown = PostingMarkdown.write("Welder", "Harbor Metals", body, "https://jobs.harbor.example/welder",
				List.of(new PostingMarkdown.Item("Drawings", "qualification", "required", "practice",
						"Read drawings and keep a weld log."),
						new PostingMarkdown.Item("Travel", "qualification", "required", "practice",
								"Travel up to 10 percent.")));
		assertThat(markdown).contains("**Company:** Harbor Metals", "**Location:** Astoria, OR",
				"**Original URL:** https://jobs.harbor.example/welder", "Read drawings and keep a weld log.",
				"## Travel requirements", "Travel up to 10 percent.");
		assertThat(markdown).doesNotContain("Compensation");
	}

	private JobUrlFetcher fetcher(JobPageClient.FetchedPage page) {
		when(pages.get(any())).thenReturn(page);
		return new JobUrlFetcher(pages, publicNames(), json);
	}

	private static JobPageClient.FetchedPage page(int status, String uri, String body) {
		return new JobPageClient.FetchedPage(status, URI.create(uri), "application/json", body);
	}

	private static JobUrlPolicy publicNames() {
		return new JobUrlPolicy(host -> List.of(InetAddress.getByAddress(new byte[] { 1, 1, 1, 1 })));
	}

}
