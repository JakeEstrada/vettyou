package com.vettyou.resumes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.vettyou.matching.SourceLine;
import com.vettyou.tailor.DraftBullet;
import com.vettyou.templates.ResumeDocument;

/**
 * Puts a checked AI draft into the standard layout. The name, contact line, skills, schools, and every job heading
 * come from the Java build of the same data. Only bullets change: each job and project shows the draft's bullets
 * for it, and nothing else. A job the draft did not write about keeps its heading with no bullets.
 */
final class DraftDocument {

	static final String EXPERIENCE = "Experience";

	static final String PROJECTS = "Projects";

	static final String EDUCATION = "Education";

	private DraftDocument() {
	}

	/** A bullet and the section and entry it was printed under. */
	record Placed(String section, String entry, DraftBullet bullet, List<SourceLine> sources) {
	}

	record Result(ResumeDocument document, List<Placed> placed) {
	}

	static Result of(ResumeDocument base, List<DraftBullet> bullets, Map<String, SourceLine> byId) {
		Map<String, List<Placed>> jobs = new LinkedHashMap<>();
		Map<String, List<Placed>> projects = new LinkedHashMap<>();
		Map<String, List<Placed>> schools = new LinkedHashMap<>();
		List<Placed> placed = new ArrayList<>();
		for (DraftBullet bullet : bullets) {
			List<SourceLine> sources = bullet.sourceIds().stream().map(byId::get).filter(line -> line != null).toList();
			String kind = sources.isEmpty() ? "job" : sources.getFirst().kind();
			switch (kind) {
				case "project" -> {
					String name = sources.getFirst().title();
					projects.computeIfAbsent(name, key -> new ArrayList<>()).add(new Placed(PROJECTS, name, bullet, sources));
				}
				case "school" -> {
					String institution = sources.getFirst().employer();
					schools.computeIfAbsent(institution, key -> new ArrayList<>())
						.add(new Placed(EDUCATION, institution, bullet, sources));
				}
				default -> jobs.computeIfAbsent(jobKey(bullet.title(), bullet.employer()), key -> new ArrayList<>())
					.add(new Placed(EXPERIENCE, entryName(bullet), bullet, sources));
			}
		}
		List<ResumeDocument.Section> sections = new ArrayList<>();
		boolean wroteExperience = false;
		boolean wroteProjects = false;
		for (ResumeDocument.Section section : base.sections()) {
			switch (section.heading()) {
				case EXPERIENCE -> {
					sections.add(experience(section, jobs, placed));
					wroteExperience = true;
				}
				case PROJECTS -> {
					projects(projects, placed).ifPresent(sections::add);
					wroteProjects = true;
				}
				case EDUCATION -> {
					if (!wroteExperience && !jobs.isEmpty()) {
						sections.add(experience(new ResumeDocument.Section(EXPERIENCE, List.of(), List.of()), jobs, placed));
						wroteExperience = true;
					}
					if (!wroteProjects) {
						projects(projects, placed).ifPresent(sections::add);
						wroteProjects = true;
					}
					sections.add(education(section, schools, placed));
				}
				default -> sections.add(section);
			}
		}
		if (!wroteExperience && !jobs.isEmpty()) {
			sections.add(experience(new ResumeDocument.Section(EXPERIENCE, List.of(), List.of()), jobs, placed));
		}
		if (!wroteProjects) {
			projects(projects, placed).ifPresent(sections::add);
		}
		if (!schools.isEmpty() && sections.stream().noneMatch(section -> EDUCATION.equals(section.heading()))) {
			sections.add(education(new ResumeDocument.Section(EDUCATION, List.of(), List.of()), schools, placed));
		}
		return new Result(new ResumeDocument(base.name(), base.contact(), List.copyOf(sections)), List.copyOf(placed));
	}

	private static ResumeDocument.Section experience(ResumeDocument.Section base, Map<String, List<Placed>> jobs,
			List<Placed> placed) {
		Map<String, List<Placed>> left = new LinkedHashMap<>(jobs);
		List<ResumeDocument.Entry> entries = new ArrayList<>();
		for (ResumeDocument.Entry entry : base.entries()) {
			String match = left.keySet().stream().filter(key -> sameJob(key, entry)).findFirst().orElse(null);
			List<Placed> mine = match == null ? List.of() : left.remove(match);
			entries.add(new ResumeDocument.Entry(entry.title(), entry.dates(), entry.subtitle(), texts(mine, placed)));
		}
		for (List<Placed> rest : left.values()) {
			DraftBullet first = rest.getFirst().bullet();
			String title = first.title().isBlank() ? first.employer() : first.title();
			String subtitle = first.title().isBlank() ? "" : first.employer();
			entries.add(new ResumeDocument.Entry(title, first.dates(), subtitle, texts(rest, placed)));
		}
		return new ResumeDocument.Section(EXPERIENCE, base.rows(), List.copyOf(entries));
	}

	private static Optional<ResumeDocument.Section> projects(Map<String, List<Placed>> projects, List<Placed> placed) {
		if (projects.isEmpty()) {
			return Optional.empty();
		}
		List<ResumeDocument.Entry> entries = new ArrayList<>();
		for (Map.Entry<String, List<Placed>> project : projects.entrySet()) {
			entries.add(new ResumeDocument.Entry(project.getKey(), "", "", texts(project.getValue(), placed)));
		}
		return Optional.of(new ResumeDocument.Section(PROJECTS, List.of(), List.copyOf(entries)));
	}

	private static ResumeDocument.Section education(ResumeDocument.Section base, Map<String, List<Placed>> schools,
			List<Placed> placed) {
		Map<String, List<Placed>> left = new LinkedHashMap<>(schools);
		List<ResumeDocument.Entry> entries = new ArrayList<>();
		for (ResumeDocument.Entry entry : base.entries()) {
			String match = left.keySet()
				.stream()
				.filter(name -> norm(entry.title()).equals(norm(name)) || norm(entry.subtitle()).equals(norm(name)))
				.findFirst()
				.orElse(null);
			List<String> bullets = new ArrayList<>(entry.bullets());
			if (match != null) {
				bullets.addAll(texts(left.remove(match), placed));
			}
			entries.add(new ResumeDocument.Entry(entry.title(), entry.dates(), entry.subtitle(), List.copyOf(bullets)));
		}
		for (Map.Entry<String, List<Placed>> school : left.entrySet()) {
			entries.add(new ResumeDocument.Entry(school.getKey(), "", "", texts(school.getValue(), placed)));
		}
		return new ResumeDocument.Section(EDUCATION, base.rows(), List.copyOf(entries));
	}

	private static List<String> texts(List<Placed> items, List<Placed> placed) {
		placed.addAll(items);
		return items.stream().map(item -> item.bullet().text()).toList();
	}

	/** The Java build prints a job as its title with "employer, location" under it, or the employer alone. */
	private static boolean sameJob(String key, ResumeDocument.Entry entry) {
		String[] parts = key.split("\\|", 2);
		String title = parts[0];
		String employer = parts.length > 1 ? parts[1] : "";
		if (title.isEmpty()) {
			return norm(entry.title()).equals(employer);
		}
		return norm(entry.title()).equals(title) && norm(entry.subtitle()).startsWith(employer);
	}

	private static String jobKey(String title, String employer) {
		return norm(title) + "|" + norm(employer);
	}

	private static String entryName(DraftBullet bullet) {
		if (bullet.title().isBlank()) {
			return bullet.employer();
		}
		return bullet.employer().isBlank() ? bullet.title() : bullet.title() + ", " + bullet.employer();
	}

	private static String norm(String value) {
		return value == null ? "" : value.replaceAll("\\s+", " ").strip().toLowerCase(Locale.ROOT);
	}

}
