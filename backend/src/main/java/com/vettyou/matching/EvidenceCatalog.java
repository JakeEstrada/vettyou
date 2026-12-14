package com.vettyou.matching;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.vettyou.knowledge.KnowledgeResponse;
import com.vettyou.profile.EducationResponse;
import com.vettyou.profile.ExperienceText;

/** The same saved lines the existing matcher numbers, plus the job facts a draft has to keep. */
@Component
public class EvidenceCatalog {

	private final LibraryLoader loader;

	public EvidenceCatalog(LibraryLoader loader) {
		this.loader = loader;
	}

	public List<SourceLine> lines(UUID userId) {
		Library library = loader.load(userId);
		Map<UUID, ExperienceText> jobs = new HashMap<>();
		for (ExperienceText job : library.jobs()) {
			jobs.put(job.id(), job);
		}
		Map<UUID, EducationResponse> schools = new HashMap<>();
		for (EducationResponse school : library.schools()) {
			schools.put(school.id(), school);
		}
		Map<UUID, KnowledgeResponse> knowledge = new HashMap<>();
		for (KnowledgeResponse entry : library.knowledge()) {
			knowledge.put(entry.id(), entry);
		}
		List<SourceLine> lines = new ArrayList<>();
		for (EvidenceLine line : EvidenceIndex.of(library).lines()) {
			if ("job".equals(line.kind())) {
				ExperienceText job = jobs.get(line.sourceId());
				if (job == null) {
					continue;
				}
				lines.add(new SourceLine(line.ref(), "job", job.employer(), job.title(), job.dates(), line.text(),
						line.heading(), line.sourceId()));
			}
			else if ("school".equals(line.kind())) {
				EducationResponse school = schools.get(line.sourceId());
				String institution = school == null ? line.label() : school.institution();
				lines.add(new SourceLine(line.ref(), "school", institution, line.text(), "", line.text(), true,
						line.sourceId(), "academic"));
			}
			else if ("project".equals(line.kind())) {
				lines.add(new SourceLine(line.ref(), "project", "", line.label(), "", line.text(), false,
						line.sourceId(), library.projectSetting(line.sourceId())));
			}
			else if ("knowledge".equals(line.kind())) {
				KnowledgeResponse entry = knowledge.get(line.sourceId());
				String employer = entry == null ? "" : entry.employer();
				String title = entry == null ? line.label() : entry.title();
				String dates = entry == null ? "" : entry.dates();
				lines.add(new SourceLine(line.ref(), "knowledge", employer, title, dates, line.text(), false,
						line.sourceId(), entry == null ? null : entry.setting()));
			}
		}
		return List.copyOf(lines);
	}

	/** Keys of saved lines that are not confirmed yet, such as a project line whose claims are still candidates. */
	public Set<String> unconfirmedKeys(UUID userId) {
		return EvidenceIndex.of(loader.load(userId))
			.lines()
			.stream()
			.filter(line -> !line.confirmed())
			.map(EvidenceLine::key)
			.collect(Collectors.toSet());
	}

	/** The key {@link MatchService#scoreResume} expects for this line. */
	public static String key(SourceLine line) {
		return EvidenceLine.key(line.kind(), line.sourceId(), line.text());
	}

}
