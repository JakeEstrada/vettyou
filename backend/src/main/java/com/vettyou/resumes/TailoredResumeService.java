package com.vettyou.resumes;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.vettyou.common.NotFoundException;
import com.vettyou.jobs.JobService;
import com.vettyou.jobs.Tailoring;
import com.vettyou.matching.EvidenceCatalog;
import com.vettyou.matching.MatchResult;
import com.vettyou.matching.MatchService;
import com.vettyou.matching.PartMatch;
import com.vettyou.matching.RankedLine;
import com.vettyou.matching.RequirementMatch;
import com.vettyou.matching.ResumePlan;
import com.vettyou.matching.ResumeSkill;
import com.vettyou.matching.SourceLine;
import com.vettyou.tailor.DraftBullet;
import com.vettyou.tailor.TailorService;
import com.vettyou.templates.AtsFirstTemplate;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Builds and keeps tailored resumes. Java picks every line from the person's confirmed data; nothing from the posting
 * is printed, and no AI is called. A built version is never changed: building again saves a new version.
 */
@Service
public class TailoredResumeService {

	private static final int FORMAT = 1;

	private final TailoredResumeRepository resumes;

	private final JobService jobs;

	private final MatchService matching;

	private final ResumeFitter fitter;

	private final AtsFirstTemplate template;

	private final JsonMapper json;

	private final TailorService tailoring;

	private final EvidenceCatalog catalog;

	private final EvidenceTrail trail;

	public TailoredResumeService(TailoredResumeRepository resumes, JobService jobs, MatchService matching,
			ResumeFitter fitter, AtsFirstTemplate template, JsonMapper json, TailorService tailoring,
			EvidenceCatalog catalog, EvidenceTrail trail) {
		this.resumes = resumes;
		this.jobs = jobs;
		this.matching = matching;
		this.fitter = fitter;
		this.template = template;
		this.json = json;
		this.tailoring = tailoring;
		this.catalog = catalog;
		this.trail = trail;
	}

	/** A downloadable file. */
	public record ResumeFile(String name, byte[] content) {
	}

	@Transactional
	public TailoredResumeResponse build(UUID userId, UUID postingId) {
		Tailoring posting = jobs.tailoring(userId, postingId);
		if (!posting.ready()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This posting has not been read yet.");
		}
		ResumePlan plan = matching.plan(userId, posting.requirements(), posting.fingerprint(), posting.body());
		ResumeFitter.Fit fit = fitter.fit(plan);
		AtsFirstTemplate.Rendered rendered = template.render(fit.document());
		String text = template.readBack(rendered.pdf());
		List<ReadCheck> checks = ReadBack.checks(fit.document(), plan.profile(), rendered, text);
		double readability = (double) checks.stream().filter(ReadCheck::passed).count() / checks.size();
		MatchResult match = matching.scoreResume(userId, posting.requirements(), fit.keys(), fit.skillRows(),
				readability);
		Snapshot snapshot = new Snapshot(FORMAT, posting.title(), posting.company(), fit.document(), match,
				plan.match().score().total(), plan.match().score().totalIfConfirmed(), readability, checks,
				fit.placed().stream().map(line -> ResumeLine.of(line, "")).toList(),
				fit.leftOff().stream().map(omitted -> ResumeLine.of(omitted.line(), omitted.reason())).toList(),
				plan.toConfirm().stream().map(line -> ResumeLine.of(line, "confirm")).toList(), fit.skills(),
				fit.skillsLeftOff(), suggestions(fit, plan, checks), workOn(match), rendered.pages(), null);
		int version = resumes.lastVersion(postingId) + 1;
		try {
			TailoredResume saved = resumes.saveAndFlush(TailoredResume.create(userId, postingId, version,
					AtsFirstTemplate.ID, json.writeValueAsString(snapshot), text, rendered.pdf(), sha256(rendered.pdf()),
					plan.sources(), match.score().total(), posting.matchedAt()));
			return response(saved, snapshot, List.of());
		}
		catch (DataIntegrityViolationException ex) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Another version of this resume was saved at the same moment. Try again.");
		}
	}

	/**
	 * Prints a reviewed AI draft as the next version. Java checks it again first: every bullet must still match the
	 * lines it cites, and none of those lines may be unconfirmed. The coverage estimate counts the cited lines, scored
	 * the same way as a standard version, so the two can be compared.
	 */
	@Transactional
	public TailoredResumeResponse buildFromDraft(UUID userId, UUID runId, int draftVersion) {
		TailorService.ExportDraft draft = tailoring.exportDraft(userId, runId, draftVersion);
		Tailoring posting = jobs.tailoring(userId, draft.postingId());
		if (!posting.ready()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This posting has not been read yet.");
		}
		Map<String, SourceLine> byId = new LinkedHashMap<>();
		for (SourceLine line : draft.lines()) {
			byId.put(line.id(), line);
		}
		Set<String> unconfirmed = catalog.unconfirmedKeys(userId);
		for (DraftBullet bullet : draft.bullets()) {
			for (String id : bullet.sourceIds()) {
				SourceLine line = byId.get(id);
				if (line != null && unconfirmed.contains(EvidenceCatalog.key(line))) {
					throw new ResponseStatusException(HttpStatus.CONFLICT, "This draft cites a line you have not "
							+ "confirmed: \"" + line.text() + "\". Confirm it on its page, or edit the draft so it does "
							+ "not use it.");
				}
			}
		}
		ResumePlan plan = matching.plan(userId, posting.requirements(), posting.fingerprint(), posting.body());
		ResumeFitter.Fit fit = fitter.fit(plan);
		DraftDocument.Result built = DraftDocument.of(fit.document(), draft.bullets(), byId);
		AtsFirstTemplate.Rendered rendered = template.render(built.document());
		String text = template.readBack(rendered.pdf());
		List<ReadCheck> checks = ReadBack.checks(built.document(), plan.profile(), rendered, text);
		double readability = (double) checks.stream().filter(ReadCheck::passed).count() / checks.size();
		Map<String, RankedLine> ranked = new LinkedHashMap<>();
		for (RankedLine line : plan.lines()) {
			ranked.putIfAbsent(line.key(), line);
		}
		Map<String, ResumeLine> cited = new LinkedHashMap<>();
		List<Snapshot.DraftLine> drafted = new ArrayList<>();
		for (DraftDocument.Placed placed : built.placed()) {
			List<ResumeLine> sources = new ArrayList<>();
			for (SourceLine source : placed.sources()) {
				String key = EvidenceCatalog.key(source);
				ResumeLine line = cited.computeIfAbsent(key, ignored -> ranked.containsKey(key)
						? ResumeLine.of(ranked.get(key), "") : unranked(source));
				sources.add(line);
			}
			drafted.add(new Snapshot.DraftLine(placed.section(), placed.entry(), placed.bullet().text(),
					List.copyOf(sources)));
		}
		MatchResult match = matching.scoreResume(userId, posting.requirements(), cited.keySet(), fit.skillRows(),
				readability);
		List<ResumeSuggestion> suggestions = new ArrayList<>();
		for (ReadCheck check : checks) {
			if (!check.passed()) {
				suggestions.add(new ResumeSuggestion("readability", check.label() + ": " + check.detail(), "", "", null));
			}
		}
		Snapshot snapshot = new Snapshot(FORMAT, posting.title(), posting.company(), built.document(), match,
				plan.match().score().total(), plan.match().score().totalIfConfirmed(), readability, checks,
				List.copyOf(cited.values()), List.of(),
				plan.toConfirm().stream().map(line -> ResumeLine.of(line, "confirm")).toList(), fit.skills(),
				fit.skillsLeftOff(), List.copyOf(suggestions), workOn(match), rendered.pages(), List.copyOf(drafted));
		int version = resumes.lastVersion(draft.postingId()) + 1;
		try {
			TailoredResume saved = resumes.saveAndFlush(TailoredResume.fromDraft(userId, draft.postingId(), version,
					AtsFirstTemplate.ID, json.writeValueAsString(snapshot), text, rendered.pdf(), sha256(rendered.pdf()),
					plan.sources(), match.score().total(), posting.matchedAt(), runId, draftVersion));
			return response(saved, snapshot, List.of());
		}
		catch (DataIntegrityViolationException ex) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Another version of this resume was saved at the same moment. Try again.");
		}
	}

	private static ResumeLine unranked(SourceLine line) {
		String label = line.title().isBlank() ? line.employer()
				: line.employer().isBlank() ? line.title() : line.title() + ", " + line.employer();
		return new ResumeLine(line.kind(), line.sourceId(), label, line.text(), 0, List.of(), "");
	}

	@Transactional(readOnly = true)
	public List<TailoredResumeSummary> list(UUID userId, UUID postingId) {
		jobs.requireOwned(userId, postingId);
		return resumes.summaries(postingId, userId);
	}

	/** Builds version 1 when this posting has none. Does not add versions on rematch. */
	public void ensureBuilt(UUID userId, UUID postingId) {
		if (!list(userId, postingId).isEmpty()) {
			return;
		}
		build(userId, postingId);
	}

	@Transactional(readOnly = true)
	public TailoredResumeResponse get(UUID userId, UUID postingId, UUID id) {
		TailoredResume resume = owned(userId, postingId, id);
		return response(resume, snapshot(resume), staleReasons(userId, resume));
	}

	/** Show Evidence: every printed bullet with the saved lines behind it, and unconfirmed matches kept apart. */
	@Transactional(readOnly = true)
	public ResumeEvidence evidence(UUID userId, UUID postingId, UUID id) {
		TailoredResume resume = owned(userId, postingId, id);
		Snapshot snapshot = snapshot(resume);
		List<ResumeEvidence.Bullet> printed = new ArrayList<>();
		if (snapshot.drafted() != null) {
			for (Snapshot.DraftLine line : snapshot.drafted()) {
				printed.add(new ResumeEvidence.Bullet(line.section(), line.entry(), line.text(),
						line.sources().stream().map(source -> trail.proof(userId, source, AI_REASON)).toList()));
			}
		}
		else {
			for (ResumeLine line : snapshot.lines()) {
				printed.add(new ResumeEvidence.Bullet(section(line.kind()), line.label(), line.text(),
						List.of(trail.proof(userId, line, reason(line)))));
			}
		}
		List<ResumeEvidence.Bullet> potential = snapshot.toConfirm()
			.stream()
			.map(line -> new ResumeEvidence.Bullet(section(line.kind()), line.label(), line.text(),
					List.of(trail.proof(userId, line, POTENTIAL_REASON))))
			.toList();
		return new ResumeEvidence(resume.getId(), resume.getVersion(), resume.getOrigin(), List.copyOf(printed),
				potential, ResumeEvidence.NOTE);
	}

	private static final String AI_REASON = "The AI writer cited this line for the bullet. Before printing, Java checked "
			+ "that the bullet's employer, title, dates, and every number come from the lines it cites.";

	private static final String POTENTIAL_REASON = "This matches the posting, but you have not confirmed it, so it is "
			+ "not on this resume.";

	private static String section(String kind) {
		return switch (kind) {
			case "project" -> DraftDocument.PROJECTS;
			case "school" -> DraftDocument.EDUCATION;
			default -> DraftDocument.EXPERIENCE;
		};
	}

	private static String reason(ResumeLine line) {
		if (line.backs().isEmpty()) {
			return "Printed as part of this entry. It shows no posting requirement, so it adds nothing to the estimate.";
		}
		String shows = String.join("; ", line.backs()
			.stream()
			.map(back -> back.part().isBlank() ? back.requirement() : back.part())
			.distinct()
			.toList());
		long share = Math.round(line.gain() * 100);
		if (share <= 0) {
			return "Shows " + shows + ". A line ranked above it already covers that, so it adds little on its own.";
		}
		return "Shows " + shows + ". It adds about " + share + "% of the posting's weighted requirements that lines "
				+ "ranked above it do not.";
	}

	@Transactional(readOnly = true)
	public ResumeFile pdf(UUID userId, UUID postingId, UUID id) {
		TailoredResume resume = owned(userId, postingId, id);
		return new ResumeFile(fileName(snapshot(resume).document().name()), resume.getPdf());
	}

	@Transactional(readOnly = true)
	public byte[] preview(UUID userId, UUID postingId, UUID id) {
		return template.preview(owned(userId, postingId, id).getPdf());
	}

	private TailoredResume owned(UUID userId, UUID postingId, UUID id) {
		return resumes.findByIdAndPostingIdAndUserId(id, postingId, userId).orElseThrow(NotFoundException::new);
	}

	private Snapshot snapshot(TailoredResume resume) {
		return json.readerFor(Snapshot.class)
			.without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
			.readValue(resume.getSnapshot());
	}

	/** Why this version no longer matches what a new build would use. Empty when it is current. */
	private List<String> staleReasons(UUID userId, TailoredResume resume) {
		Tailoring posting = jobs.tailoring(userId, resume.getPostingId());
		if (posting.failed()) {
			return List.of("Reading the posting again failed, so this version can't be compared with it. Read it "
					+ "again from its match page.");
		}
		if (!posting.ready()) {
			return List.of("The posting is being read again. Build a new version once it is ready.");
		}
		List<String> reasons = new ArrayList<>();
		if (!Objects.equals(posting.matchedAt(), resume.getMatchedAt())) {
			reasons.add("The posting was checked against your evidence again after this version was built.");
		}
		ResumePlan plan = matching.plan(userId, posting.requirements(), posting.fingerprint(), posting.body());
		if (!plan.sources().equals(resume.getSourcesHash())) {
			reasons.add("Your profile, jobs, projects, education, skills, or answers changed after this version was "
					+ "built.");
		}
		return List.copyOf(reasons);
	}

	private TailoredResumeResponse response(TailoredResume resume, Snapshot snapshot, List<String> stale) {
		return new TailoredResumeResponse(resume.getId(), resume.getPostingId(), resume.getVersion(),
				resume.getTemplate(), resume.getCreatedAt(), snapshot.postingTitle(), snapshot.postingCompany(),
				!stale.isEmpty(), stale, snapshot.match().score(), snapshot.evidenceTotal(),
				snapshot.evidenceTotalIfConfirmed(), snapshot.match().requirements(), snapshot.readability(),
				snapshot.checks(), snapshot.lines(), snapshot.leftOff(), snapshot.toConfirm(), snapshot.skills(),
				snapshot.skillsLeftOff(), snapshot.suggestions(), snapshot.workOn(), snapshot.document(),
				resume.getPlainText(), snapshot.pages(), resume.getPdfSha256(), highlights(snapshot),
				resume.getOrigin(), resume.getTailorRunId(), resume.getDraftVersion());
	}

	/** Boxes on the first-page PNG for printed lines that count toward the estimate. */
	private List<ResumeHighlight> highlights(Snapshot snapshot) {
		Map<String, String> why = new LinkedHashMap<>();
		if (snapshot.drafted() != null) {
			for (Snapshot.DraftLine line : snapshot.drafted()) {
				String reasons = String.join("; ", line.sources()
					.stream()
					.filter(source -> !source.backs().isEmpty())
					.map(TailoredResumeService::why)
					.distinct()
					.toList());
				if (!reasons.isEmpty()) {
					why.putIfAbsent(line.text(), reasons);
				}
			}
		}
		else {
			for (ResumeLine line : snapshot.lines()) {
				if (!line.backs().isEmpty()) {
					why.putIfAbsent(line.text(), why(line));
				}
			}
		}
		if (why.isEmpty()) {
			return List.of();
		}
		List<ResumeHighlight> marks = new ArrayList<>();
		for (AtsFirstTemplate.Mark mark : template.marks(snapshot.document(), List.copyOf(why.keySet()))) {
			marks.add(new ResumeHighlight(mark.text(), why.getOrDefault(mark.text(), ""),
					mark.boxes().stream()
						.map((box) -> new HighlightBox(box.x(), box.y(), box.width(), box.height()))
						.toList()));
		}
		return List.copyOf(marks);
	}

	private static String why(ResumeLine line) {
		LinkedHashMap<String, Boolean> parts = new LinkedHashMap<>();
		for (var back : line.backs()) {
			String text = back.part() + " — " + back.requirement();
			if ("transferable".equals(back.support())) {
				text += " (transferable)";
			}
			parts.putIfAbsent(text, true);
		}
		return String.join("; ", parts.keySet());
	}

	/** Changes to the person's own data that would let the next version show more. */
	private static List<ResumeSuggestion> suggestions(ResumeFitter.Fit fit, ResumePlan plan, List<ReadCheck> checks) {
		List<ResumeSuggestion> suggestions = new ArrayList<>();
		for (ResumeFitter.Omitted omitted : fit.leftOff()) {
			RankedLine line = omitted.line();
			if (ResumeFitter.SPACE.equals(omitted.reason()) && line.gain() > 0) {
				suggestions.add(new ResumeSuggestion("space", "This line matches the posting but did not fit on one "
						+ "page. Shortening it, or longer lines placed above it, would make room.", line.text(),
						line.kind(), line.sourceId()));
			}
			else if (ResumeFitter.TOO_LONG.equals(omitted.reason()) && !line.backs().isEmpty()) {
				suggestions.add(new ResumeSuggestion("too_long", "This line matches the posting but is too long to "
						+ "print as one bullet. Split it into shorter lines on its " + kindName(line.kind()) + " page.",
						line.text(), line.kind(), line.sourceId()));
			}
		}
		for (RankedLine line : plan.toConfirm()) {
			suggestions.add(new ResumeSuggestion("confirm", "This project line matches the posting. Confirm it on the "
					+ "project page if it is accurate, then build again.", line.text(), line.kind(), line.sourceId()));
		}
		if (!fit.skillsLeftOff().isEmpty()) {
			suggestions.add(new ResumeSuggestion("skills", "These kept skills did not fit: "
					+ String.join(", ", fit.skillsLeftOff().stream().map(ResumeSkill::shown).toList()) + ".", "", "",
					null));
		}
		for (ReadCheck check : checks) {
			if (!check.passed()) {
				suggestions.add(new ResumeSuggestion("readability", check.label() + ": " + check.detail(), "", "",
						null));
			}
		}
		return List.copyOf(suggestions);
	}

	/** What the posting asks for that no line of the person's can show yet, once each. */
	public static List<WorkOnItem> workOn(MatchResult match) {
		Map<String, WorkOnItem> items = new LinkedHashMap<>();
		for (RequirementMatch item : match.requirements()) {
			switch (item.status()) {
				case "gap" -> items.putIfAbsent(key(item.skill()), new WorkOnItem(item.skill(), "", item.group(), "gap",
						"You said you don't have this."));
				case "unclear" -> {
					if (item.canMarkMet() && item.answer() == null) {
						items.putIfAbsent(key(item.skill()), new WorkOnItem(item.skill(), "", item.group(), "unclear",
								"Your saved text can't settle this. Answer it on the match page."));
					}
				}
				case "direct", "met" -> {
				}
				default -> {
					if ("any".equals(item.logic())) {
						if (item.parts().stream().allMatch(part -> missing(part.status()))) {
							items.putIfAbsent(key(item.skill()), workOn(item, "", "not_shown"));
						}
						break;
					}
					for (PartMatch part : item.parts()) {
						if (missing(part.status())) {
							items.putIfAbsent(key(part.text()), workOn(item, part.text(), part.status()));
						}
					}
				}
			}
		}
		return List.copyOf(items.values());
	}

	private static boolean missing(String status) {
		return "not_shown".equals(status) || "changed".equals(status);
	}

	private static WorkOnItem workOn(RequirementMatch item, String part, String status) {
		String reason = "changed".equals(status)
				? "A line this relied on was edited or removed. Check the posting again from its match page."
				: "None of your saved lines show this. If you have done it, add it to a job or project.";
		return new WorkOnItem(item.skill(), part, item.group(), status, reason);
	}

	private static String key(String text) {
		return text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
	}

	private static String kindName(String kind) {
		return "project".equals(kind) ? "project" : "job";
	}

	/** "Avery-Chen-resume.pdf", or "resume.pdf" without a usable name. */
	static String fileName(String name) {
		String base = name.replaceAll("[^A-Za-z0-9]+", "-").replaceAll("^-+|-+$", "");
		return base.isEmpty() ? "resume.pdf" : base + "-resume.pdf";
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
