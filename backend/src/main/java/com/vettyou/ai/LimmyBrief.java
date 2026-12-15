package com.vettyou.ai;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.vettyou.applications.ApplicationResponse;
import com.vettyou.applications.ApplicationService;
import com.vettyou.evidence.ClaimView;
import com.vettyou.evidence.EvidenceClaim;
import com.vettyou.evidence.EvidenceService;
import com.vettyou.jobs.JobPostingSummary;
import com.vettyou.jobs.JobService;
import com.vettyou.knowledge.KnowledgeResponse;
import com.vettyou.knowledge.KnowledgeService;
import com.vettyou.profile.EducationResponse;
import com.vettyou.profile.EducationService;
import com.vettyou.profile.ExperienceService;
import com.vettyou.profile.ExperienceText;
import com.vettyou.profile.ProfileResponse;
import com.vettyou.profile.ProfileService;
import com.vettyou.projects.ProjectService;
import com.vettyou.projects.ProjectSummary;

/**
 * The signed-in account's saved record, loaded for one Limmy turn. Nothing here is written, and nothing is shared
 * with another account.
 */
@Component
public class LimmyBrief {

	static final int LIMIT = 12000;

	private final ProfileService profiles;

	private final ExperienceService experiences;

	private final EducationService educations;

	private final ProjectService projects;

	private final EvidenceService evidence;

	private final KnowledgeService knowledge;

	private final ApplicationService applications;

	private final JobService jobs;

	public LimmyBrief(ProfileService profiles, ExperienceService experiences, EducationService educations,
			ProjectService projects, EvidenceService evidence, KnowledgeService knowledge,
			ApplicationService applications, JobService jobs) {
		this.profiles = profiles;
		this.experiences = experiences;
		this.educations = educations;
		this.projects = projects;
		this.evidence = evidence;
		this.knowledge = knowledge;
		this.applications = applications;
		this.jobs = jobs;
	}

	@Transactional(readOnly = true)
	public String forUser(UUID userId) {
		return render(profiles.forUser(userId), experiences.texts(userId), educations.list(userId), projects.list(userId),
				evidence.claimsFor(userId), knowledge.list(userId), applications.list(userId), jobs.list(userId));
	}

	static String render(ProfileResponse profile, List<ExperienceText> jobs, List<EducationResponse> schools,
			List<ProjectSummary> projects, List<ClaimView> claims, List<KnowledgeResponse> knowledge,
			List<ApplicationResponse> applications, List<JobPostingSummary> postings) {
		StringBuilder text = new StringBuilder();
		text.append("This account's saved record is not a resume. It is the skills, projects, awards, certifications, ");
		text.append("and accomplishments saved before a resume is tailored to a job. Use only this account. ");
		text.append("Approved lines may be spoken. Waiting lines are not facts. ");
		text.append("Rejected lines are omitted. A job posting is not a fact about this person.\n");
		boolean any = false;
		any |= profile(text, profile);
		any |= work(text, jobs);
		any |= schools(text, schools);
		any |= projects(text, projects);
		any |= claims(text, claims);
		any |= knowledge(text, knowledge);
		any |= applications(text, applications);
		any |= postings(text, postings);
		if (!any) {
			text.append("Nothing is saved on this account yet.\n");
		}
		if (text.length() > LIMIT) {
			return text.substring(0, LIMIT).strip() + "\nSome later lines were left out so this reply can stay fast.";
		}
		return text.toString().strip();
	}

	private static boolean profile(StringBuilder text, ProfileResponse profile) {
		if (profile == null || blank(profile.displayName(), profile.location(), profile.phone(), profile.email(),
				profile.website(), profile.linkedin())) {
			return false;
		}
		text.append("Profile: ");
		append(text, profile.displayName());
		append(text, profile.location());
		append(text, profile.phone());
		append(text, profile.email());
		append(text, profile.website());
		append(text, profile.linkedin());
		text.append('\n');
		return true;
	}

	private static boolean work(StringBuilder text, List<ExperienceText> jobs) {
		if (jobs == null || jobs.isEmpty()) {
			return false;
		}
		text.append("Approved work:\n");
		for (ExperienceText job : jobs) {
			text.append("- ").append(job.label());
			if (!job.dates().isBlank()) {
				text.append(" (").append(job.dates()).append(')');
			}
			text.append('\n');
			if (!job.body().isBlank()) {
				text.append(clip(job.body(), 800)).append('\n');
			}
		}
		return true;
	}

	private static boolean schools(StringBuilder text, List<EducationResponse> schools) {
		if (schools == null || schools.isEmpty()) {
			return false;
		}
		text.append("Schools:\n");
		for (EducationResponse school : schools) {
			text.append("- ").append(school.credential()).append(" in ").append(school.fieldOfStudy());
			text.append(" at ").append(school.institution()).append('\n');
		}
		return true;
	}

	private static boolean projects(StringBuilder text, List<ProjectSummary> projects) {
		if (projects == null || projects.isEmpty()) {
			return false;
		}
		text.append("Projects:\n");
		for (ProjectSummary project : projects) {
			text.append("- ").append(project.name()).append(" (").append(project.setting()).append(')');
			if (project.summary() != null && !project.summary().isBlank()) {
				text.append(": ").append(clip(project.summary(), 400));
			}
			text.append('\n');
		}
		return true;
	}

	private static boolean claims(StringBuilder text, List<ClaimView> claims) {
		if (claims == null || claims.isEmpty()) {
			return false;
		}
		boolean any = false;
		StringBuilder approved = new StringBuilder();
		StringBuilder waiting = new StringBuilder();
		for (ClaimView claim : claims) {
			if (EvidenceClaim.REJECTED.equals(claim.status()) || claim.quote() == null || claim.quote().isBlank()) {
				continue;
			}
			String row = "- " + claim.quote().strip() + "\n";
			if (claim.approved()) {
				approved.append(row);
			}
			else if (claim.candidate()) {
				waiting.append(row);
			}
		}
		if (!approved.isEmpty()) {
			text.append("Approved lines:\n").append(approved);
			any = true;
		}
		if (!waiting.isEmpty()) {
			text.append("Waiting for approval. Do not speak these as facts:\n").append(waiting);
			any = true;
		}
		return any;
	}

	private static boolean knowledge(StringBuilder text, List<KnowledgeResponse> knowledge) {
		if (knowledge == null || knowledge.isEmpty()) {
			return false;
		}
		StringBuilder approved = new StringBuilder();
		StringBuilder waiting = new StringBuilder();
		for (KnowledgeResponse entry : knowledge) {
			if ("rejected".equals(entry.status())) {
				continue;
			}
			String words = entry.normalizedText() == null || entry.normalizedText().isBlank() ? entry.originalText()
					: entry.normalizedText();
			if (words == null || words.isBlank()) {
				continue;
			}
			StringBuilder row = "approved".equals(entry.status()) ? approved : waiting;
			row.append("- ").append(entry.sourceType()).append(": ");
			if (entry.title() != null && !entry.title().isBlank()) {
				row.append(entry.title()).append(": ");
			}
			row.append(clip(words, 400)).append('\n');
		}
		boolean any = false;
		if (!approved.isEmpty()) {
			text.append("Approved answers:\n").append(approved);
			any = true;
		}
		if (!waiting.isEmpty()) {
			text.append("Waiting for approval. Do not speak these as facts:\n").append(waiting);
			any = true;
		}
		return any;
	}

	private static boolean applications(StringBuilder text, List<ApplicationResponse> applications) {
		if (applications == null || applications.isEmpty()) {
			return false;
		}
		text.append("Applications this person is tracking:\n");
		for (ApplicationResponse application : applications) {
			text.append("- ").append(application.title()).append(" at ").append(application.company());
			text.append(" (").append(application.status()).append(")\n");
		}
		return true;
	}

	private static boolean postings(StringBuilder text, List<JobPostingSummary> postings) {
		if (postings == null || postings.isEmpty()) {
			return false;
		}
		text.append("Saved job postings. These describe the job, not this person:\n");
		for (JobPostingSummary posting : postings) {
			text.append("- ").append(posting.title()).append(" at ").append(posting.company());
			text.append(" (").append(posting.status()).append(")\n");
		}
		return true;
	}

	private static void append(StringBuilder text, String value) {
		if (value != null && !value.isBlank()) {
			if (text.charAt(text.length() - 1) != ' ') {
				text.append(", ");
			}
			text.append(value.strip());
		}
	}

	private static boolean blank(String... values) {
		for (String value : values) {
			if (value != null && !value.isBlank()) {
				return false;
			}
		}
		return true;
	}

	private static String clip(String value, int max) {
		String text = value.strip().replaceAll("\\s+", " ");
		if (text.length() <= max) {
			return text;
		}
		return text.substring(0, max).strip() + "…";
	}

}
