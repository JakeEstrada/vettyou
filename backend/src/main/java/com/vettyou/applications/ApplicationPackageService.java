package com.vettyou.applications;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.vettyou.ai.AiUsageService;
import com.vettyou.ai.OpenAiClient;
import com.vettyou.common.NotFoundException;
import com.vettyou.interview.InterviewQuestionResponse;
import com.vettyou.interview.InterviewService;
import com.vettyou.jobs.JobPostingResponse;
import com.vettyou.jobs.JobService;
import com.vettyou.knowledge.KnowledgeEntry;
import com.vettyou.knowledge.KnowledgeEntryRepository;
import com.vettyou.matching.MatchResult;
import com.vettyou.resumes.ReadCheck;
import com.vettyou.resumes.ResumeLine;
import com.vettyou.resumes.TailoredResumeResponse;
import com.vettyou.resumes.TailoredResumeService;
import com.vettyou.resumes.TailoredResumeSummary;
import com.vettyou.resumes.WorkOnItem;
import com.vettyou.tailor.DraftView;
import com.vettyou.tailor.TailorRunResponse;
import com.vettyou.tailor.TailorService;

/**
 * Gathers what was generated for one posting. It reads the existing services and builds nothing new: no model call,
 * no new resume version, no status change. Every lookup is scoped to the signed-in account.
 */
@Service
public class ApplicationPackageService {

	private static final String QUALIFICATION = "How much of this posting your confirmed evidence shows, whether or not "
			+ "it fits on one page. It changes when your saved record changes, not when a resume is rebuilt.";

	private static final String COVERAGE = "How much of the posting this resume version prints, counting only printed "
			+ "lines, job titles, schools, and the skills section. It uses the qualification match's requirement weights "
			+ "plus a readability factor for this PDF, so the two numbers have different bases. A requirement missing "
			+ "here but met in the qualification match was left off this page, not something you lack.";

	private static final String READABILITY = "Vettyou extracted the text from this PDF and checked the headings, "
			+ "contact details, and that every printed line reads back in order. It is a check of the file, not a "
			+ "match score.";

	private final JobService jobs;

	private final TailoredResumeService resumes;

	private final TailorService tailoring;

	private final InterviewService interviews;

	private final ApplicationRepository applications;

	private final KnowledgeEntryRepository knowledge;

	private final AiUsageService usage;

	private final OpenAiClient ai;

	public ApplicationPackageService(JobService jobs, TailoredResumeService resumes, TailorService tailoring,
			InterviewService interviews, ApplicationRepository applications, KnowledgeEntryRepository knowledge,
			AiUsageService usage, OpenAiClient ai) {
		this.jobs = jobs;
		this.resumes = resumes;
		this.tailoring = tailoring;
		this.interviews = interviews;
		this.applications = applications;
		this.knowledge = knowledge;
		this.usage = usage;
		this.ai = ai;
	}

	/** One downloadable file. */
	public record PackageFile(String name, String contentType, byte[] content) {
	}

	public ApplicationPackage get(UUID userId, UUID postingId, UUID resumeId) {
		JobPostingResponse posting = jobs.get(userId, postingId);
		boolean ready = "ready".equals(posting.status());
		List<TailoredResumeSummary> versions = resumes.list(userId, postingId);
		Optional<Application> application = applications.findFirstByUserIdAndPostingIdOrderByCreatedAtAsc(userId,
				postingId);
		UUID sentId = application.map(Application::getSentResumeId).orElse(null);
		UUID selectedId = selected(versions, resumeId, sentId);
		TailoredResumeResponse resume = selectedId == null ? null : resumes.get(userId, postingId, selectedId);
		List<InterviewQuestionResponse> questions = interviews.list(userId, postingId);
		Optional<TailorRunResponse> run = tailoring.latest(userId, postingId);
		TailoredResumeResponse newest = versions.isEmpty() ? null
				: versions.getFirst().id().equals(selectedId) ? resume
						: resumes.get(userId, postingId, versions.getFirst().id());
		boolean evidenceChanged = posting.evidenceChanged() || (newest != null && newest.stale());
		ApplicationPackage.Measure qualification = ready
				? new ApplicationPackage.Measure("Qualification match", posting.score().total(), QUALIFICATION,
						posting.score(), null, null)
				: null;
		ApplicationPackage.Measure coverage = resume == null ? null
				: new ApplicationPackage.Measure("Resume coverage", resume.score().total(), COVERAGE, resume.score(),
						resume.version(), resume.origin());
		ApplicationPackage.Readability readability = resume == null ? null
				: new ApplicationPackage.Readability((int) resume.checks().stream().filter(ReadCheck::passed).count(),
						resume.checks().size(), resume.pages(), resume.checks(), READABILITY, resume.version());
		List<WorkOnItem> missing = ready
				? TailoredResumeService.workOn(new MatchResult(posting.requirements(), posting.score(),
						posting.evidenceChanged()))
				: List.of();
		return new ApplicationPackage(posting.id(), posting.title(), posting.company(), posting.pay(), posting.status(),
				posting.error(), posting.reader(), posting.matcher(), jobs.source(userId, postingId), qualification,
				coverage, readability,
				versions.stream()
					.map(version -> new ApplicationPackage.Version(version.id(), version.version(), version.origin(),
							version.createdAt(), version.total(), version.id().equals(sentId)))
					.toList(),
				selectedId, missing, resume == null ? 0 : resume.toConfirm().size(), interview(questions),
				evidenceChanged, resume == null ? List.of() : resume.staleReasons(),
				ready && (versions.isEmpty() || evidenceChanged),
				ai.enabled(), run.map(found -> aiRun(found, versions)).orElse(null),
				application.map(ApplicationPackageService::draft).orElse(null), coverLetter(userId, application),
				usage.generation(userId, postingId).orElse(null), documents(postingId, ready, selectedId),
				ApplicationPackage.NOTE);
	}

	/** {@code Missing_Qualifications.md}: what the posting asks for that the person's confirmed record does not show. */
	public String missingMarkdown(UUID userId, UUID postingId) {
		JobPostingResponse posting = ready(userId, postingId);
		List<WorkOnItem> missing = TailoredResumeService.workOn(new MatchResult(posting.requirements(),
				posting.score(), posting.evidenceChanged()));
		List<TailoredResumeSummary> versions = resumes.list(userId, postingId);
		List<ResumeLine> unconfirmed = versions.isEmpty() ? List.of()
				: resumes.get(userId, postingId, versions.getFirst().id()).toConfirm();
		StringBuilder out = new StringBuilder();
		out.append("# Missing qualifications\n\n");
		out.append(heading(posting)).append("\n\n");
		out.append("Vettyou estimate. Not an employer's ATS score or a hiring probability. Nothing here is added to a ")
			.append("resume: add a line to your record only if you have done it.\n\n");
		section(out, "Not shown by your saved record", missing, "not_shown");
		section(out, "A line this relied on changed", missing, "changed");
		section(out, "You said you don't have this", missing, "gap");
		section(out, "Needs your answer", missing, "unclear");
		if (!unconfirmed.isEmpty()) {
			out.append("## On your record but not confirmed\n\n");
			out.append("These match the posting. They stay off the resume until you confirm them.\n\n");
			for (ResumeLine line : unconfirmed) {
				out.append("- ").append(oneLine(line.text())).append(" (").append(oneLine(line.label())).append(")\n");
			}
			out.append('\n');
		}
		if (missing.isEmpty() && unconfirmed.isEmpty()) {
			out.append("Your saved record shows every requirement Vettyou read from this posting.\n");
		}
		return out.toString();
	}

	/**
	 * The package as one ZIP: the chosen resume version, the structured and original job text, the compatibility
	 * report, the missing qualifications, and the cover letter attached to the application when it is approved. A
	 * {@code SHA256SUMS.txt} lists every file.
	 */
	public PackageFile zip(UUID userId, UUID postingId, UUID resumeId) {
		JobPostingResponse posting = ready(userId, postingId);
		List<TailoredResumeSummary> versions = resumes.list(userId, postingId);
		Optional<Application> application = applications.findFirstByUserIdAndPostingIdOrderByCreatedAtAsc(userId,
				postingId);
		UUID selectedId = selected(versions, resumeId,
				application.map(Application::getSentResumeId).orElse(null));
		if (selectedId == null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "No resume version has been built for this posting yet.");
		}
		Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("Resume.pdf", resumes.pdf(userId, postingId, selectedId).content());
		files.put("Job.md", utf8(jobs.structuredMarkdown(userId, postingId)));
		files.put("Job_Original.md", utf8(jobs.postingMarkdown(userId, postingId)));
		files.put("Compatibility_Report.pdf", jobs.reportPdf(userId, postingId));
		files.put("Missing_Qualifications.md", utf8(missingMarkdown(userId, postingId)));
		approvedLetter(userId, application).ifPresent(letter -> files.put("Cover_Letter.md",
				utf8("# " + (letter.getTitle().isBlank() ? "Cover letter" : letter.getTitle()) + "\n\n"
						+ letter.getOriginalText() + "\n")));
		StringBuilder sums = new StringBuilder();
		for (Map.Entry<String, byte[]> file : files.entrySet()) {
			sums.append(sha256(file.getValue())).append("  ").append(file.getKey()).append('\n');
		}
		files.put("SHA256SUMS.txt", utf8(sums.toString()));
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
			for (Map.Entry<String, byte[]> file : files.entrySet()) {
				zip.putNextEntry(new ZipEntry(file.getKey()));
				zip.write(file.getValue());
				zip.closeEntry();
			}
		}
		catch (IOException ex) {
			throw new IllegalStateException("Could not write the package ZIP.", ex);
		}
		return new PackageFile(fileBase(posting) + "-application-package.zip", "application/zip", bytes.toByteArray());
	}

	/** The requested version, or the one frozen when applied, or the newest. Null when none exists. */
	private static UUID selected(List<TailoredResumeSummary> versions, UUID requested, UUID sent) {
		if (requested != null) {
			return versions.stream()
				.map(TailoredResumeSummary::id)
				.filter(requested::equals)
				.findFirst()
				.orElseThrow(NotFoundException::new);
		}
		if (sent != null && versions.stream().anyMatch(version -> version.id().equals(sent))) {
			return sent;
		}
		return versions.isEmpty() ? null : versions.getFirst().id();
	}

	private JobPostingResponse ready(UUID userId, UUID postingId) {
		JobPostingResponse posting = jobs.get(userId, postingId);
		if (!"ready".equals(posting.status())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This posting has not been read yet.");
		}
		return posting;
	}

	private static ApplicationPackage.Interview interview(List<InterviewQuestionResponse> questions) {
		int open = 0;
		int answered = 0;
		int dismissed = 0;
		int waiting = 0;
		int approved = 0;
		int rejected = 0;
		for (InterviewQuestionResponse question : questions) {
			switch (question.status()) {
				case "open" -> open++;
				case "dismissed" -> dismissed++;
				default -> {
					answered++;
					switch (question.knowledgeStatus() == null ? "" : question.knowledgeStatus()) {
						case KnowledgeEntry.APPROVED -> approved++;
						case KnowledgeEntry.REJECTED -> rejected++;
						default -> waiting++;
					}
				}
			}
		}
		return new ApplicationPackage.Interview(open, answered, dismissed, waiting, approved, rejected);
	}

	private static ApplicationPackage.AiRun aiRun(TailorRunResponse run, List<TailoredResumeSummary> versions) {
		List<DraftView> drafts = run.drafts();
		Integer latest = drafts.isEmpty() ? null : drafts.getLast().version();
		List<Integer> printed = versions.stream()
			.filter(version -> run.id().equals(version.tailorRunId()) && version.draftVersion() != null)
			.map(TailoredResumeSummary::draftVersion)
			.distinct()
			.sorted()
			.toList();
		return new ApplicationPackage.AiRun(run.id(), run.status(), run.error(), drafts.size(), latest, printed);
	}

	private static ApplicationPackage.DraftApplication draft(Application application) {
		return new ApplicationPackage.DraftApplication(application.getId(), application.getStatus(),
				application.getSnappedAt(), application.getSentResumeId(), application.getSentResumeVersion(),
				application.getSentScore());
	}

	private ApplicationPackage.CoverLetter coverLetter(UUID userId, Optional<Application> application) {
		return letter(userId, application)
			.map(entry -> new ApplicationPackage.CoverLetter(entry.getId(), entry.getTitle(), entry.getStatus()))
			.orElse(null);
	}

	private Optional<KnowledgeEntry> approvedLetter(UUID userId, Optional<Application> application) {
		return letter(userId, application).filter(entry -> KnowledgeEntry.APPROVED.equals(entry.getStatus()));
	}

	private Optional<KnowledgeEntry> letter(UUID userId, Optional<Application> application) {
		return application.map(Application::getCoverLetterId)
			.flatMap(id -> knowledge.findByIdAndUserId(id, userId))
			.filter(entry -> "cover_letter".equals(entry.getSourceType()));
	}

	private static List<ApplicationPackage.Document> documents(UUID postingId, boolean ready, UUID resumeId) {
		String base = "/api/v1/jobs/" + postingId;
		String notRead = "Available once the posting has been read.";
		List<ApplicationPackage.Document> documents = new ArrayList<>();
		documents.add(new ApplicationPackage.Document("Resume.pdf",
				resumeId == null ? "" : base + "/resumes/" + resumeId + "/resume.pdf", resumeId != null,
				resumeId == null ? "Built automatically once the posting is matched." : ""));
		documents.add(new ApplicationPackage.Document("Job.md", base + "/structured.md", true, ""));
		documents.add(new ApplicationPackage.Document("Job_Original.md", base + "/posting.md", true, ""));
		documents.add(new ApplicationPackage.Document("Compatibility_Report.pdf", base + "/report.pdf", ready,
				ready ? "" : notRead));
		documents.add(new ApplicationPackage.Document("Missing_Qualifications.md", base + "/package/missing.md", ready,
				ready ? "" : notRead));
		boolean zip = ready && resumeId != null;
		documents.add(new ApplicationPackage.Document("Application package (ZIP)",
				zip ? base + "/package.zip?resume=" + resumeId : "", zip, zip ? "" : notRead));
		return List.copyOf(documents);
	}

	private static void section(StringBuilder out, String title, List<WorkOnItem> items, String status) {
		List<WorkOnItem> mine = items.stream().filter(item -> status.equals(item.status())).toList();
		if (mine.isEmpty()) {
			return;
		}
		out.append("## ").append(title).append("\n\n");
		for (WorkOnItem item : mine) {
			out.append("- **").append(oneLine(item.requirement())).append("**");
			if (!item.part().isBlank()) {
				out.append(": ").append(oneLine(item.part()));
			}
			out.append(" (").append(item.group()).append("). ").append(oneLine(item.reason())).append('\n');
		}
		out.append('\n');
	}

	private static String heading(JobPostingResponse posting) {
		String title = posting.title().isBlank() ? "Job posting" : posting.title();
		return posting.company().isBlank() ? "**" + oneLine(title) + "**"
				: "**" + oneLine(title) + "** at " + oneLine(posting.company());
	}

	private static String fileBase(JobPostingResponse posting) {
		String base = (posting.company() + " " + posting.title()).replaceAll("[^A-Za-z0-9]+", "-")
			.replaceAll("^-+|-+$", "");
		if (base.length() > 60) {
			base = base.substring(0, 60).replaceAll("-+$", "");
		}
		return base.isEmpty() ? "vettyou" : base;
	}

	private static String oneLine(String text) {
		return text == null ? "" : text.replaceAll("\\s+", " ").strip();
	}

	private static byte[] utf8(String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	private static String sha256(byte[] content) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
