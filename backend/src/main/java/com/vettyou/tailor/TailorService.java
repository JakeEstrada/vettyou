package com.vettyou.tailor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.vettyou.ai.AiActor;
import com.vettyou.ai.OpenAiClient;
import com.vettyou.common.InvalidFieldsException;
import com.vettyou.common.NotFoundException;
import com.vettyou.jobs.JobPosting;
import com.vettyou.jobs.JobPostingRepository;
import com.vettyou.jobs.JobRequirement;
import com.vettyou.jobs.JobRequirementRepository;
import com.vettyou.matching.EvidenceCatalog;
import com.vettyou.matching.SourceLine;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
public class TailorService {

	private static final Logger log = LoggerFactory.getLogger(TailorService.class);

	private static final List<String> BUSY = List.of(TailorRun.ANALYZING, TailorRun.WRITING, TailorRun.REVIEWING);

	private static final TypeReference<List<RequirementItem>> REQUIREMENTS = new TypeReference<>() {
	};

	private static final TypeReference<List<RequirementMatch>> MATCHES = new TypeReference<>() {
	};

	private static final TypeReference<List<DraftBullet>> BULLETS = new TypeReference<>() {
	};

	private static final TypeReference<List<Finding>> FINDINGS = new TypeReference<>() {
	};

	private static final TypeReference<List<VectorHit>> NEAREST = new TypeReference<>() {
	};

	private final TailorRunRepository runs;

	private final TailorDraftRepository drafts;

	private final JobPostingRepository postings;

	private final JobRequirementRepository requirements;

	private final EvidenceCatalog evidence;

	private final TailorWorkflow workflow;

	private final AgentHarness harness;

	private final TransactionTemplate transactions;

	private final JsonMapper json;

	public TailorService(TailorRunRepository runs, TailorDraftRepository drafts, JobPostingRepository postings,
			JobRequirementRepository requirements, EvidenceCatalog evidence, TailorAgents agents, AgentHarness harness,
			TransactionTemplate transactions, JsonMapper json) {
		this.runs = runs;
		this.drafts = drafts;
		this.postings = postings;
		this.requirements = requirements;
		this.evidence = evidence;
		this.workflow = new TailorWorkflow(agents);
		this.harness = harness;
		this.transactions = transactions;
		this.json = json;
	}

	/** {@code started} is false when a run for this posting is already working; that run is returned instead. */
	public record Started(TailorRunResponse run, boolean started) {
	}

	/** A reviewed draft checked again against the person's current lines, ready to print. */
	public record ExportDraft(UUID runId, UUID postingId, int version, List<DraftBullet> bullets,
			List<SourceLine> lines) {
	}

	public Started start(UUID userId, UUID postingId) {
		if (postings.findByIdAndUserId(postingId, userId).isEmpty()) {
			throw new NotFoundException();
		}
		Optional<TailorRun> working = runs.findFirstByUserIdAndPostingIdOrderByCreatedAtDesc(userId, postingId)
			.filter(run -> BUSY.contains(run.getStatus()));
		if (working.isPresent()) {
			TailorRun run = working.get();
			return new Started(response(run, drafts.findByRunIdAndUserIdOrderByVersionAsc(run.getId(), userId)), false);
		}
		TailorRun run = runs.save(TailorRun.start(userId, postingId));
		return new Started(response(run, List.of()), true);
	}

	/** The newest run for a posting, if there is one. */
	public Optional<TailorRunResponse> latest(UUID userId, UUID postingId) {
		return runs.findFirstByUserIdAndPostingIdOrderByCreatedAtDesc(userId, postingId)
			.map(run -> response(run, drafts.findByRunIdAndUserIdOrderByVersionAsc(run.getId(), userId)));
	}

	public TailorRunResponse get(UUID userId, UUID runId) {
		TailorRun run = runs.findByIdAndUserId(runId, userId).orElseThrow(NotFoundException::new);
		return response(run, drafts.findByRunIdAndUserIdOrderByVersionAsc(runId, userId));
	}

	public TailorRunResponse beginWriting(UUID userId, UUID runId) {
		TailorRun run = runs.findByIdAndUserId(runId, userId).orElseThrow(NotFoundException::new);
		if (!TailorRun.MATCHED.equals(run.getStatus())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Match the posting before writing a draft.");
		}
		run.writing();
		return response(runs.save(run), drafts.findByRunIdAndUserIdOrderByVersionAsc(runId, userId));
	}

	/**
	 * Stops a working run and keeps what already finished: drafts stay, a finished match stays. A model call already
	 * sent still completes; its answer is not saved.
	 */
	public TailorRunResponse cancel(UUID userId, UUID runId) {
		TailorRun run = runs.findByIdAndUserId(runId, userId).orElseThrow(NotFoundException::new);
		if (!BUSY.contains(run.getStatus())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This run is not working on anything.");
		}
		List<TailorDraft> versions = drafts.findByRunIdAndUserIdOrderByVersionAsc(runId, userId);
		if (TailorRun.ANALYZING.equals(run.getStatus())) {
			run.fail("You stopped this run before the match finished.");
		}
		else if (!versions.isEmpty()) {
			run.ready(run.getMatches());
		}
		else {
			run.backToMatched();
		}
		return response(runs.save(run), versions);
	}

	/**
	 * Picks a failed run up from the last step that finished, so finished model work is not paid for twice.
	 * {@code started} is true when the match has to run again.
	 */
	public Started retry(UUID userId, UUID runId) {
		TailorRun run = runs.findByIdAndUserId(runId, userId).orElseThrow(NotFoundException::new);
		if (!TailorRun.FAILED.equals(run.getStatus())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Only a failed run can be tried again.");
		}
		List<TailorDraft> versions = drafts.findByRunIdAndUserIdOrderByVersionAsc(runId, userId);
		boolean rematch = false;
		if (!versions.isEmpty()) {
			run.ready(run.getMatches());
		}
		else if (!run.getAnalysis().isBlank() && !run.getMatches().isBlank()) {
			run.backToMatched();
		}
		else {
			run.restart();
			rematch = true;
		}
		return new Started(response(runs.save(run), versions), rematch);
	}

	public TailorRunResponse edit(UUID userId, UUID runId, DraftEditRequest request) {
		TailorRun run = runs.findByIdAndUserId(runId, userId).orElseThrow(NotFoundException::new);
		if (!TailorRun.READY.equals(run.getStatus())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "A draft can be edited after it is ready.");
		}
		List<RequirementItem> requirements = read(run.getAnalysis(), REQUIREMENTS);
		List<RequirementMatch> matches = read(run.getMatches(), MATCHES);
		List<SourceLine> lines = evidence.lines(userId);
		List<TailorChecks.RawBullet> raw = request.bullets().stream()
			.map(bullet -> new TailorChecks.RawBullet(bullet.employer(), bullet.title(), bullet.dates(), bullet.text(),
					bullet.sourceIds()))
			.toList();
		List<DraftBullet> bullets;
		try {
			bullets = TailorChecks.bullets(raw, lines);
		}
		catch (TailorInvalid ex) {
			throw new InvalidFieldsException("bullets", ex.getMessage());
		}
		int version = nextVersion(runId, userId);
		Scoreboard records = TailorScore.records(requirements, matches);
		Scoreboard shown = TailorScore.draft(requirements, matches, bullets, List.of());
		drafts.save(TailorDraft.create(runId, userId, version, "manual", write(bullets), "[]", write(records),
				write(shown)));
		return response(run, drafts.findByRunIdAndUserIdOrderByVersionAsc(runId, userId));
	}

	public TailorRunResponse beginReview(UUID userId, UUID runId, int version) {
		TailorRun run = runs.findByIdAndUserId(runId, userId).orElseThrow(NotFoundException::new);
		if (!TailorRun.READY.equals(run.getStatus())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "The run is not ready to review.");
		}
		if (drafts.findByRunIdAndUserIdAndVersion(runId, userId, version).isEmpty()) {
			throw new NotFoundException();
		}
		run.reviewing();
		return response(runs.save(run), drafts.findByRunIdAndUserIdOrderByVersionAsc(runId, userId));
	}

	/**
	 * A draft to print as a resume version. Every bullet is checked again against the person's current lines, because
	 * a line it cites may have been edited or removed since it was written.
	 */
	public ExportDraft exportDraft(UUID userId, UUID runId, int version) {
		TailorRun run = runs.findByIdAndUserId(runId, userId).orElseThrow(NotFoundException::new);
		if (!TailorRun.READY.equals(run.getStatus())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "A draft can be printed once the run is ready.");
		}
		TailorDraft draft = drafts.findByRunIdAndUserIdAndVersion(runId, userId, version)
			.orElseThrow(NotFoundException::new);
		List<SourceLine> lines = evidence.lines(userId);
		List<TailorChecks.RawBullet> raw = read(draft.getBullets(), BULLETS).stream()
			.map(bullet -> new TailorChecks.RawBullet(bullet.employer(), bullet.title(), bullet.dates(), bullet.text(),
					bullet.sourceIds()))
			.toList();
		if (raw.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This draft has no bullets to print.");
		}
		try {
			return new ExportDraft(runId, run.getPostingId(), version, TailorChecks.bullets(raw, lines), lines);
		}
		catch (TailorInvalid ex) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Your saved lines changed since this draft was written, so it can't be printed as is. "
							+ ex.getMessage() + " Write a new draft or edit this one.");
		}
	}

	public void analyzeAndMatch(UUID runId) {
		try {
			Loaded loaded = transactions.execute(status -> load(runId, TailorRun.ANALYZING));
			if (loaded == null) {
				return;
			}
			TailorWorkflow.MatchStage stage;
			try (AiActor.Pinned pinned = AiActor.pin(loaded.userId(), loaded.postingId(), runId, "tailor_match")) {
				stage = harness.match(loaded.userId(), loaded.body(), loaded.lines(), loaded.read());
			}
			transactions.executeWithoutResult(status -> runs.findById(runId).ifPresent(run -> {
				if (TailorRun.ANALYZING.equals(run.getStatus())) {
					run.matched(write(stage.requirements()), write(stage.matches()), write(stage.nearest()));
					runs.save(run);
				}
			}));
		}
		catch (OpenAiClient.AiException ex) {
			fail(runId, ex.getMessage());
		}
		catch (RuntimeException ex) {
			log.error("Tailor run {} failed while matching", runId, ex);
			fail(runId, "Something went wrong matching this posting.");
		}
	}

	public void writeAndRevise(UUID runId) {
		try {
			Loaded loaded = transactions.execute(status -> load(runId, TailorRun.WRITING));
			if (loaded == null) {
				return;
			}
			TailorWorkflow.WriteResult result;
			try (AiActor.Pinned pinned = AiActor.pin(loaded.userId(), loaded.postingId(), runId, "tailor_write")) {
				result = workflow.write(loaded.body(), loaded.requirements(), loaded.matches(), loaded.lines());
			}
			transactions.executeWithoutResult(status -> runs.findById(runId).ifPresent(run -> {
				if (!TailorRun.WRITING.equals(run.getStatus())) {
					return;
				}
				int version = nextVersion(runId, run.getUserId());
				for (TailorWorkflow.DraftVersion draft : result.versions()) {
					drafts.save(TailorDraft.create(runId, run.getUserId(), version++, "writer", write(draft.bullets()),
							write(draft.review().findings()), write(draft.records()), write(draft.draft())));
				}
				run.ready(write(result.matches()));
				runs.save(run);
			}));
		}
		catch (OpenAiClient.AiException ex) {
			fail(runId, ex.getMessage());
		}
		catch (RuntimeException ex) {
			log.error("Tailor run {} failed while writing", runId, ex);
			fail(runId, "Something went wrong writing this draft.");
		}
	}

	public void reviewVersion(UUID runId, int version) {
		try {
			Loaded loaded = transactions.execute(status -> load(runId, TailorRun.REVIEWING));
			if (loaded == null) {
				return;
			}
			TailorDraft draft = transactions
				.execute(status -> drafts.findByRunIdAndUserIdAndVersion(runId, loaded.userId(), version).orElse(null));
			if (draft == null) {
				fail(runId, "That draft was not found.");
				return;
			}
			List<DraftBullet> bullets = read(draft.getBullets(), BULLETS);
			TailorWorkflow.DraftVersion reviewed;
			try (AiActor.Pinned pinned = AiActor.pin(loaded.userId(), loaded.postingId(), runId, "tailor_review")) {
				reviewed = workflow.review(loaded.body(), loaded.requirements(), loaded.matches(), loaded.lines(),
						bullets);
			}
			transactions.executeWithoutResult(status -> runs.findById(runId).ifPresent(run -> {
				if (!TailorRun.REVIEWING.equals(run.getStatus())) {
					return;
				}
				drafts.findByRunIdAndUserIdAndVersion(runId, loaded.userId(), version).ifPresent(saved -> {
					saved.reviewed(write(reviewed.review().findings()), write(reviewed.records()),
							write(reviewed.draft()));
					drafts.save(saved);
				});
				run.ready(run.getMatches());
				runs.save(run);
			}));
		}
		catch (OpenAiClient.AiException ex) {
			fail(runId, ex.getMessage());
		}
		catch (RuntimeException ex) {
			log.error("Tailor run {} failed while reviewing", runId, ex);
			fail(runId, "Something went wrong reviewing this draft.");
		}
	}

	private int nextVersion(UUID runId, UUID userId) {
		return drafts.findByRunIdAndUserIdOrderByVersionAsc(runId, userId).stream()
			.mapToInt(TailorDraft::getVersion)
			.max()
			.orElse(0) + 1;
	}

	private Loaded load(UUID runId, String expected) {
		TailorRun run = runs.findById(runId).orElse(null);
		if (run == null || !expected.equals(run.getStatus())) {
			return null;
		}
		JobPosting posting = postings.findByIdAndUserId(run.getPostingId(), run.getUserId())
			.orElseThrow(NotFoundException::new);
		List<RequirementItem> requirements = read(run.getAnalysis(), REQUIREMENTS);
		List<RequirementMatch> matches = read(run.getMatches(), MATCHES);
		return new Loaded(run.getUserId(), posting.getId(), posting.getBody(), evidence.lines(run.getUserId()),
				requirements, matches, alreadyRead(posting));
	}

	/**
	 * The posting's model reading, when there is one. Its quotes were checked against this posting's text, so the run
	 * does not read the posting a second time. A rules reading is not reused; the run reads the posting with the model.
	 */
	private List<RequirementItem> alreadyRead(JobPosting posting) {
		if (!JobPosting.READY.equals(posting.getStatus()) || !posting.getReader().startsWith("openai")) {
			return List.of();
		}
		List<RequirementItem> items = new ArrayList<>();
		for (JobRequirement requirement : requirements.findByPostingIdOrderByPositionAsc(posting.getId())) {
			if (!requirement.getUserId().equals(posting.getUserId()) || requirement.getQuote().isBlank()) {
				continue;
			}
			String group = "responsibility".equals(requirement.getKind()) ? "responsibility"
					: "preferred".equals(requirement.getImportance()) ? "preferred" : "required";
			items.add(new RequirementItem("R" + (items.size() + 1), group, requirement.getSkill(),
					requirement.getQuote()));
		}
		return List.copyOf(items);
	}

	private void fail(UUID runId, String message) {
		transactions.executeWithoutResult(status -> runs.findById(runId).ifPresent(run -> {
			if (!TailorRun.READY.equals(run.getStatus()) && !TailorRun.MATCHED.equals(run.getStatus())) {
				run.fail(message);
				runs.save(run);
			}
		}));
	}

	private TailorRunResponse response(TailorRun run, List<TailorDraft> versions) {
		List<RequirementItem> requirements = read(run.getAnalysis(), REQUIREMENTS);
		List<RequirementMatch> matches = read(run.getMatches(), MATCHES);
		List<VectorHit> nearest = read(run.getNearest(), NEAREST);
		List<MatchRow> rows = new ArrayList<>();
		for (RequirementItem requirement : requirements) {
			RequirementMatch match = matches.stream()
				.filter(item -> item.requirementId().equals(requirement.id()))
				.findFirst()
				.orElse(new RequirementMatch(requirement.id(), "missing", "Not judged.", List.of()));
			List<VectorHit> hits = nearest.stream().filter(hit -> hit.requirementId().equals(requirement.id())).toList();
			rows.add(new MatchRow(requirement.id(), requirement.group(), requirement.text(), requirement.quote(),
					match.support(), match.explanation(), match.evidence(), hits));
		}
		List<DraftView> views = versions.stream()
			.map(draft -> new DraftView(draft.getVersion(), draft.getOrigin(), read(draft.getBullets(), BULLETS),
					read(draft.getFindings(), FINDINGS), readScore(draft.getRecordScore()),
					readScore(draft.getDraftScore()), draft.getCreatedAt()))
			.toList();
		Scoreboard records = requirements.isEmpty() || matches.isEmpty() ? null
				: TailorScore.records(requirements, matches);
		return new TailorRunResponse(run.getId(), run.getPostingId(), run.getStatus(), run.getError(), rows, records,
				views, run.getCreatedAt(), run.getUpdatedAt());
	}

	private <T> List<T> read(String text, TypeReference<List<T>> type) {
		if (text == null || text.isBlank()) {
			return List.of();
		}
		return json.readValue(text, type);
	}

	private Scoreboard readScore(String text) {
		if (text == null || text.isBlank()) {
			return null;
		}
		return json.readValue(text, Scoreboard.class);
	}

	private String write(Object value) {
		return json.writeValueAsString(value);
	}

	private record Loaded(UUID userId, UUID postingId, String body, List<SourceLine> lines,
			List<RequirementItem> requirements, List<RequirementMatch> matches, List<RequirementItem> read) {
	}

}
