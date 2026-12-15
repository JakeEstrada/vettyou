package com.vettyou.applications;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.vettyou.common.InvalidFieldsException;
import com.vettyou.common.NotFoundException;
import com.vettyou.jobs.JobPosting;
import com.vettyou.jobs.JobPostingRepository;
import com.vettyou.knowledge.KnowledgeEntry;
import com.vettyou.knowledge.KnowledgeEntryRepository;
import com.vettyou.resumes.TailoredResumeRepository;
import com.vettyou.resumes.TailoredResumeSummary;

@Service
public class ApplicationService {

	private final ApplicationRepository applications;

	private final ApplicationStatusEventRepository events;

	private final JobPostingRepository postings;

	private final TailoredResumeRepository resumes;

	private final KnowledgeEntryRepository knowledge;

	public ApplicationService(ApplicationRepository applications, ApplicationStatusEventRepository events,
			JobPostingRepository postings, TailoredResumeRepository resumes, KnowledgeEntryRepository knowledge) {
		this.applications = applications;
		this.events = events;
		this.postings = postings;
		this.resumes = resumes;
		this.knowledge = knowledge;
	}

	@Transactional(readOnly = true)
	public List<ApplicationResponse> list(UUID userId) {
		return applications.findByUserIdOrderByCreatedAtDesc(userId).stream().map(this::response).toList();
	}

	@Transactional
	public HistoryImportResponse importHistory(UUID userId, HistoryImportRequest request) {
		List<HistoryJobRequest> jobs = request.jobs();
		Set<String> seen = new HashSet<>();
		for (Application existing : applications.findByUserIdOrderByCreatedAtDesc(userId)) {
			seen.add(HistoryPosting.key(existing.getTitle(), existing.getCompany()));
		}
		for (JobPosting existing : postings.findByUserIdOrderByCreatedAtDesc(userId)) {
			seen.add(HistoryPosting.key(existing.getTitle(), existing.getCompany()));
		}
		List<ApplicationResponse> imported = new ArrayList<>();
		int skipped = 0;
		for (HistoryJobRequest job : jobs) {
			if (HistoryPosting.skip(job)) {
				skipped++;
				continue;
			}
			String title = HistoryPosting.title(job);
			String company = HistoryPosting.company(job);
			if (!seen.add(HistoryPosting.key(title, company))) {
				skipped++;
				continue;
			}
			JobPosting posting = postings
				.save(JobPosting.fromHistory(userId, title, company, HistoryPosting.body(job)));
			Application application = applications.save(Application.create(userId,
					new ApplicationRequest(title, company, HistoryPosting.location(job), HistoryPosting.pay(job),
							"draft", posting.getId(), null, HistoryPosting.notes(job), null)));
			events.save(ApplicationStatusEvent.record(userId, application.getId(), application.getStatus(), ""));
			imported.add(response(application));
		}
		return new HistoryImportResponse(imported.size(), skipped, imported);
	}

	/** Opens a draft for a posting that does not have one yet. Does not mark it applied. */
	@Transactional
	public void ensureDraft(UUID userId, UUID postingId, String title, String company, String pay) {
		if (applications.existsByUserIdAndPostingId(userId, postingId)) {
			return;
		}
		String heading = title == null || title.isBlank() ? "Job posting" : title.strip();
		Application application = Application.create(userId,
				new ApplicationRequest(heading, company == null ? "" : company, "", pay == null ? "" : pay, "draft",
						postingId, null, "", null));
		applications.save(application);
		events.save(ApplicationStatusEvent.record(userId, application.getId(), application.getStatus(), ""));
	}

	@Transactional
	public ApplicationResponse create(UUID userId, ApplicationRequest request) {
		String status = Application.statusOf(request.status(), "draft");
		if (status == null) {
			throw new InvalidFieldsException("status", "Use one of the saved application statuses.");
		}
		requirePosting(userId, request.postingId());
		if (request.postingId() != null && applications.existsByUserIdAndPostingId(userId, request.postingId())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"This posting already has an application. Open it from the applications page.");
		}
		Application application = Application.create(userId, request);
		freeze(application, request.coverLetterId());
		applications.save(application);
		events.save(ApplicationStatusEvent.record(userId, application.getId(), application.getStatus(), ""));
		return response(application);
	}

	@Transactional
	public ApplicationResponse update(UUID userId, UUID id, ApplicationRequest request) {
		Application application = owned(userId, id);
		String status = Application.statusOf(request.status(), application.getStatus());
		if (status == null) {
			throw new InvalidFieldsException("status", "Use one of the saved application statuses.");
		}
		requirePosting(userId, request.postingId());
		String previous = application.getStatus();
		application.apply(request, false);
		freeze(application, request.coverLetterId());
		applications.save(application);
		if (!previous.equals(application.getStatus())) {
			events.save(ApplicationStatusEvent.record(userId, application.getId(), application.getStatus(),
					application.getNotes()));
		}
		return response(application);
	}

	@Transactional
	public void delete(UUID userId, UUID id) {
		applications.delete(owned(userId, id));
	}

	/** Throws not found unless this account owns the application. */
	@Transactional(readOnly = true)
	public void requireOwned(UUID userId, UUID id) {
		owned(userId, id);
	}

	@Transactional(readOnly = true)
	public List<ApplicationHint> hints(UUID userId) {
		return applications.findByUserIdOrderByCreatedAtDesc(userId)
			.stream()
			.map((application) -> new ApplicationHint(application.getId(), application.getTitle(), application.getCompany()))
			.toList();
	}

	@Transactional
	public ApplicationResponse createFromMail(UUID userId, String title, String company, String status, Instant mailAt,
			String note) {
		String next = Application.statusOf(status, "applied");
		if (next == null) {
			throw new InvalidFieldsException("status", "Use one of the saved application statuses.");
		}
		String heading = title == null || title.isBlank() ? "Email from " + (company == null ? "mailbox" : company.strip())
				: title.strip();
		Application application = Application.fromMail(userId, heading, company, next, mailAt, note);
		freeze(application, null);
		applications.save(application);
		events.save(ApplicationStatusEvent.record(userId, application.getId(), next, note));
		return response(application);
	}

	@Transactional
	public ApplicationResponse markFromMail(UUID userId, UUID id, String status, Instant mailAt, String note) {
		Application application = owned(userId, id);
		String next = Application.statusOf(status, application.getStatus());
		if (next == null) {
			throw new InvalidFieldsException("status", "Use one of the saved application statuses.");
		}
		String previous = application.getStatus();
		application.markFromMail(next, mailAt);
		freeze(application, null);
		applications.save(application);
		if (!previous.equals(next)) {
			events.save(ApplicationStatusEvent.record(userId, id, next, note));
		}
		return response(application);
	}

	private Application owned(UUID userId, UUID id) {
		return applications.findByIdAndUserId(id, userId).orElseThrow(NotFoundException::new);
	}

	private void requirePosting(UUID userId, UUID postingId) {
		if (postingId == null) {
			return;
		}
		JobPosting posting = postings.findByIdAndUserId(postingId, userId).orElseThrow(NotFoundException::new);
		if (!posting.getUserId().equals(userId)) {
			throw new NotFoundException();
		}
	}

	@Transactional(readOnly = true)
	public ApplicationSummary summary(UUID userId) {
		Map<String, Integer> counts = new LinkedHashMap<>();
		for (String status : Application.STATUS_ORDER) {
			counts.put(status, 0);
		}
		for (Application application : applications.findByUserIdOrderByCreatedAtDesc(userId)) {
			counts.merge(application.getStatus(), 1, Integer::sum);
		}
		int unanswered = counts.getOrDefault("no_reply", 0);
		int rejected = counts.getOrDefault("rejected", 0);
		int answered = rejected + counts.getOrDefault("moving_forward", 0) + counts.getOrDefault("interview", 0)
				+ counts.getOrDefault("offer", 0) + counts.getOrDefault("withdrawn", 0);
		Integer rejectionRate = answered == 0 ? null : (rejected * 100) / answered;
		return new ApplicationSummary(counts, unanswered, rejectionRate, ApplicationSummary.NOTE);
	}

	private ApplicationResponse response(Application application) {
		Integer estimate = application.getSnappedAt() != null ? application.getSentScore() : estimateOf(application);
		return ApplicationResponse.from(application, estimate,
				events.findByApplicationIdAndUserIdOrderByCreatedAtAsc(application.getId(), application.getUserId()));
	}

	/** Records the resume version, score, and cover letter the first time the status is applied. */
	private void freeze(Application application, UUID coverLetterId) {
		if (!"applied".equals(application.getStatus()) || application.getSnappedAt() != null) {
			return;
		}
		UUID resumeId = null;
		Integer version = null;
		Integer score = null;
		if (application.getPostingId() != null) {
			List<TailoredResumeSummary> versions = resumes.summaries(application.getPostingId(), application.getUserId());
			if (!versions.isEmpty()) {
				TailoredResumeSummary latest = versions.getFirst();
				resumeId = latest.id();
				version = latest.version();
				score = latest.total();
			}
		}
		if (coverLetterId != null) {
			KnowledgeEntry letter = knowledge.findByIdAndUserId(coverLetterId, application.getUserId())
				.orElseThrow(NotFoundException::new);
			if (!"cover_letter".equals(letter.getSourceType())) {
				throw new InvalidFieldsException("coverLetterId", "Choose a cover letter from this account.");
			}
			if (KnowledgeEntry.REJECTED.equals(letter.getStatus())) {
				throw new InvalidFieldsException("coverLetterId", "A rejected cover letter cannot be the one you sent.");
			}
		}
		application.snap(resumeId, version, score, coverLetterId, Instant.now());
	}

	private Integer estimateOf(Application application) {
		if (application.getPostingId() == null) {
			return null;
		}
		List<TailoredResumeSummary> versions = resumes.summaries(application.getPostingId(), application.getUserId());
		return versions.isEmpty() ? null : versions.getFirst().total();
	}

}
