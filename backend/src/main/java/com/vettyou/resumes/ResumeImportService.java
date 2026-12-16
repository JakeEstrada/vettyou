package com.vettyou.resumes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vettyou.common.InvalidFieldsException;
import com.vettyou.common.LineText;
import com.vettyou.evidence.ReadmeParser;
import com.vettyou.knowledge.KnowledgeRequest;
import com.vettyou.knowledge.KnowledgeResponse;
import com.vettyou.knowledge.KnowledgeService;
import com.vettyou.profile.EducationRequest;
import com.vettyou.profile.EducationResponse;
import com.vettyou.profile.EducationService;
import com.vettyou.profile.ExperienceRequest;
import com.vettyou.profile.ExperienceResponse;
import com.vettyou.profile.ExperienceService;
import com.vettyou.profile.ExperienceSummary;
import com.vettyou.profile.ProfileRequest;
import com.vettyou.profile.ProfileResponse;
import com.vettyou.profile.ProfileService;
import com.vettyou.projects.ProjectDetailsRequest;
import com.vettyou.projects.ProjectResponse;
import com.vettyou.projects.ProjectService;
import com.vettyou.projects.ProjectSummary;
import com.vettyou.projects.ReadmeUploadRequest;
import com.vettyou.resumes.ResumeImportResponse.Added;
import com.vettyou.resumes.ResumeParser.Contact;
import com.vettyou.resumes.ResumeParser.Job;
import com.vettyou.resumes.ResumeParser.Parsed;
import com.vettyou.resumes.ResumeParser.ProjectBlock;
import com.vettyou.resumes.ResumeParser.School;

@Service
public class ResumeImportService {

	private final ResumeFileReader files;

	private final ResumeParser parser;

	private final ResumeUploadRepository uploads;

	private final ProfileService profiles;

	private final ExperienceService experiences;

	private final EducationService educations;

	private final ProjectService projects;

	private final KnowledgeService knowledge;

	private final ReadmeParser readmes;

	public ResumeImportService(ResumeFileReader files, ResumeParser parser, ResumeUploadRepository uploads,
			ProfileService profiles, ExperienceService experiences, EducationService educations, ProjectService projects,
			KnowledgeService knowledge, ReadmeParser readmes) {
		this.files = files;
		this.parser = parser;
		this.uploads = uploads;
		this.profiles = profiles;
		this.experiences = experiences;
		this.educations = educations;
		this.projects = projects;
		this.knowledge = knowledge;
		this.readmes = readmes;
	}

	@Transactional
	public ResumeImportResponse importResume(UUID userId, String email, ResumeUploadRequest request) {
		String text = files.text(request);
		uploads.save(ResumeUpload.create(userId, request.fileName().trim(), text));
		String kind = DocumentKind.of(request.fileName(), text);
		List<String> skipped = new ArrayList<>();
		if (DocumentKind.README.equals(kind)) {
			return readme(userId, email, request.fileName(), text, skipped);
		}
		if (DocumentKind.COVER_LETTER.equals(kind)) {
			return letter(userId, email, request.fileName(), text, skipped);
		}
		Parsed parsed = parser.parse(text);
		ProfileResponse profile = mergeProfile(email, parsed.contact(), skipped);
		storeSummary(userId, parsed.summary(), skipped);
		return new ResumeImportResponse(profile, jobs(email, parsed.jobs(), skipped),
				projects(userId, parsed.projects(), skipped), schools(userId, parsed.schools(), skipped), skipped,
				List.of(), DocumentKind.RESUME);
	}

	private void storeSummary(UUID userId, String summary, List<String> skipped) {
		if (summary == null || summary.isBlank()) {
			return;
		}
		if (knowledge.existsHash(userId, LineText.sha256(LineText.normalize(summary)))) {
			skipped.add("The summary was already saved.");
			return;
		}
		try {
			knowledge.create(userId, new KnowledgeRequest("summary", "", "", null, null, summary, "", "professional"));
		}
		catch (InvalidFieldsException ex) {
			skipped.add("The summary could not be saved.");
		}
	}

	private ResumeImportResponse readme(UUID userId, String email, String fileName, String text, List<String> skipped) {
		String title = readmes.title(text, fileName);
		for (ProjectSummary existing : projects.list(userId)) {
			if (existing.name().equalsIgnoreCase(title.strip())) {
				skipped.add(title + " was already saved.");
				return new ResumeImportResponse(profiles.get(email), List.of(), List.of(), List.of(), skipped, List.of(),
						DocumentKind.README);
			}
		}
		ProjectResponse saved = projects.importExtractedText(userId, fileName.trim(), text);
		return new ResumeImportResponse(profiles.get(email), List.of(), List.of(new Added(saved.id(), saved.name())),
				List.of(), skipped, List.of(), DocumentKind.README);
	}

	private ResumeImportResponse letter(UUID userId, String email, String fileName, String text, List<String> skipped) {
		return new ResumeImportResponse(profiles.get(email), List.of(), List.of(), List.of(), skipped,
				storeLetter(userId, fileName, text, skipped), DocumentKind.COVER_LETTER);
	}

	private ProfileResponse mergeProfile(String email, Contact contact, List<String> skipped) {
		ProfileResponse current = profiles.get(email);
		String name = prefer(contact.name(), current.displayName());
		if (name.isBlank()) {
			skipped.add("No name found, so the profile was left as it was.");
			return current;
		}
		return profiles.save(email, new ProfileRequest(name, prefer(contact.email(), current.email()),
				prefer(contact.phone(), current.phone()),
				prefer(contact.location(), current.location()), prefer(contact.website(), current.website()),
				prefer(contact.linkedin(), current.linkedin())));
	}

	private List<Added> jobs(String email, List<Job> found, List<String> skipped) {
		Set<String> seen = new HashSet<>();
		Map<String, ExperienceSummary> noEmployer = new HashMap<>();
		for (ExperienceSummary existing : experiences.list(email)) {
			seen.add(key(existing.employer(), existing.title()));
			if (existing.employer().equalsIgnoreCase(existing.title())) {
				noEmployer.put(key(existing.title()), existing);
			}
		}
		List<Added> added = new ArrayList<>();
		for (int index = found.size() - 1; index >= 0; index--) {
			Job job = found.get(index);
			String label = job.title() + " at " + job.employer();
			if (!seen.add(key(job.employer(), job.title()))) {
				skipped.add(label + " was already saved.");
				continue;
			}
			ExperienceSummary earlier = noEmployer.remove(key(job.title()));
			if (earlier != null) {
				fillEmployer(email, earlier.id(), job);
				skipped.add(label + " was already saved. The employer was filled in from this file.");
				continue;
			}
			var saved = experiences.create(email, new ExperienceRequest(job.employer(), job.title(), job.location(),
					job.start(), job.end(), job.current(), job.body()));
			added.add(new Added(saved.id(), label));
		}
		return added.reversed();
	}

	/**
	 * An earlier read saved the title as the employer. The saved dates and lines stay as they are, since the person
	 * may have edited them.
	 */
	private void fillEmployer(String email, UUID id, Job job) {
		ExperienceResponse saved = experiences.get(email, id);
		String location = saved.location() == null || saved.location().isBlank() ? job.location() : saved.location();
		experiences.update(email, id, new ExperienceRequest(job.employer(), saved.title(), location, saved.startDate(),
				saved.endDate(), saved.current(), saved.body()));
	}

	private List<Added> projects(UUID userId, List<ProjectBlock> found, List<String> skipped) {
		Set<String> seen = new HashSet<>();
		for (ProjectSummary existing : projects.list(userId)) {
			seen.add(key(existing.name()));
		}
		List<Added> added = new ArrayList<>();
		for (int index = found.size() - 1; index >= 0; index--) {
			ProjectBlock block = found.get(index);
			if (!seen.add(key(block.name()))) {
				skipped.add(block.name() + " was already saved.");
				continue;
			}
			ProjectResponse saved = projects.importReadme(userId,
					new ReadmeUploadRequest(block.name() + ".txt", block.markdown()));
			if (!block.url().isBlank()) {
				boolean github = block.url().toLowerCase(Locale.ROOT).contains("github.com");
				saved = projects.update(userId, saved.id(), new ProjectDetailsRequest(saved.summary(),
						github ? block.url() : saved.repoUrl(), github ? saved.liveUrl() : block.url(), null));
			}
			added.add(new Added(saved.id(), saved.name()));
		}
		return added.reversed();
	}

	private List<Added> schools(UUID userId, List<School> found, List<String> skipped) {
		Set<String> seen = new HashSet<>();
		for (EducationResponse existing : educations.list(userId)) {
			seen.add(key(existing.institution(), existing.credential()));
		}
		List<Added> added = new ArrayList<>();
		for (int index = found.size() - 1; index >= 0; index--) {
			School school = found.get(index);
			String label = school.credential().isBlank() ? school.institution()
					: school.institution() + ", " + school.credential();
			if (!seen.add(key(school.institution(), school.credential()))) {
				skipped.add(label + " was already saved.");
				continue;
			}
			EducationResponse saved = educations.create(userId, new EducationRequest(school.institution(),
					school.credential(), school.field(), school.start(), school.end()));
			added.add(new Added(saved.id(), label));
		}
		return added.reversed();
	}

	private List<Added> storeLetter(UUID userId, String fileName, String text, List<String> skipped) {
		String title = stem(fileName);
		List<Added> added = new ArrayList<>();
		for (String chunk : chunks(text)) {
			if (chunk.split(" ").length < 2) {
				skipped.add(title + " is too short to save.");
				continue;
			}
			String normalized = LineText.normalize(chunk);
			if (knowledge.existsHash(userId, LineText.sha256(normalized))) {
				skipped.add(title + " was already saved.");
				continue;
			}
			try {
				KnowledgeResponse created = knowledge.create(userId, new KnowledgeRequest("cover_letter", "", title, null,
						null, chunk, "", "professional"));
				added.add(new Added(created.id(), title));
			}
			catch (InvalidFieldsException ex) {
				skipped.add(title + " could not be saved.");
			}
		}
		return added;
	}

	private static String prefer(String incoming, String current) {
		return incoming == null || incoming.isBlank() ? current : incoming;
	}

	private static List<String> chunks(String text) {
		String trimmed = text == null ? "" : text.strip();
		List<String> chunks = new ArrayList<>();
		int at = 0;
		while (at < trimmed.length()) {
			int end = Math.min(trimmed.length(), at + 4000);
			if (end < trimmed.length()) {
				int breakAt = trimmed.lastIndexOf('\n', end);
				if (breakAt > at + 200) {
					end = breakAt;
				}
			}
			String chunk = trimmed.substring(at, end).strip();
			if (!chunk.isEmpty()) {
				chunks.add(chunk);
			}
			at = Math.max(end, at + 1);
		}
		return chunks;
	}

	private static String stem(String fileName) {
		String base = fileName.strip().replaceFirst("(?i)\\.(pdf|txt|md|markdown)$", "").replaceAll("[-_]+", " ").strip();
		if (base.length() > 160) {
			base = base.substring(0, 160).strip();
		}
		return base.isEmpty() ? "Cover letter" : base;
	}

	private static String key(String... parts) {
		return String.join("\n", parts).trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
	}

}
