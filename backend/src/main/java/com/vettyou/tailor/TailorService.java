package com.vettyou.tailor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.vettyou.ai.OpenAiClient;
import com.vettyou.common.InvalidFieldsException;
import com.vettyou.common.NotFoundException;
import com.vettyou.jobs.JobPostingRepository;
import com.vettyou.matching.EvidenceCatalog;
import com.vettyou.matching.SourceLine;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
public class TailorService {

	private static final Logger log = LoggerFactory.getLogger(TailorService.class);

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

	private final EvidenceCatalog evidence;

	private final TailorWorkflow workflow;

	private final AgentHarness harness;

	private final TransactionTemplate transactions;

	private final JsonMapper json;

	public TailorService(TailorRunRepository runs, TailorDraftRepository drafts, JobPostingRepository postings,
			EvidenceCatalog evidence, TailorAgents agents, AgentHarness harness, TransactionTemplate transactions,
			JsonMapper json) {
		this.runs = runs;
		this.drafts = drafts;
		this.postings = postings;
		this.evidence = evidence;
		this.workflow = new TailorWorkflow(agents);
		this.harness = harness;
		this.transactions = transactions;
		this.json = json;
	}

	public TailorRunResponse start(UUID userId, UUID postingId) {
		if (postings.findByIdAndUserId(postingId, userId).isEmpty()) {
			throw new NotFoundException();
		}
		TailorRun run = runs.save(TailorRun.start(userId, postingId));
		return response(run, List.of());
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

	public void analyzeAndMatch(UUID runId) {
		try {
			Loaded loaded = transactions.execute(status -> load(runId, TailorRun.ANALYZING));
			if (loaded == null) {
				return;
			}
			TailorWorkflow.MatchStage stage = harness.match(loaded.userId(), loaded.body(), loaded.lines());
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
			TailorWorkflow.WriteResult result = workflow.write(loaded.body(), loaded.requirements(), loaded.matches(),
					loaded.lines());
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
			TailorWorkflow.DraftVersion reviewed = workflow.review(loaded.body(), loaded.requirements(),
					loaded.matches(), loaded.lines(), bullets);
			transactions.executeWithoutResult(status -> {
				drafts.findByRunIdAndUserIdAndVersion(runId, loaded.userId(), version).ifPresent(saved -> {
					saved.reviewed(write(reviewed.review().findings()), write(reviewed.records()),
							write(reviewed.draft()));
					drafts.save(saved);
				});
				runs.findById(runId).ifPresent(run -> {
					if (TailorRun.REVIEWING.equals(run.getStatus())) {
						run.ready(run.getMatches());
						runs.save(run);
					}
				});
			});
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
		String body = postings.findByIdAndUserId(run.getPostingId(), run.getUserId())
			.orElseThrow(NotFoundException::new)
			.getBody();
		List<RequirementItem> requirements = read(run.getAnalysis(), REQUIREMENTS);
		List<RequirementMatch> matches = read(run.getMatches(), MATCHES);
		return new Loaded(run.getUserId(), body, evidence.lines(run.getUserId()), requirements, matches);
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
		return new TailorRunResponse(run.getId(), run.getPostingId(), run.getStatus(), run.getError(), rows, views,
				run.getCreatedAt(), run.getUpdatedAt());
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

	private record Loaded(UUID userId, String body, List<SourceLine> lines, List<RequirementItem> requirements,
			List<RequirementMatch> matches) {
	}

}
