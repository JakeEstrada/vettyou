package com.vettyou.interview;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.vettyou.common.NotFoundException;
import com.vettyou.jobs.JobService;
import com.vettyou.knowledge.KnowledgeEntry;
import com.vettyou.knowledge.KnowledgeEntryRepository;
import com.vettyou.knowledge.KnowledgeRequest;
import com.vettyou.knowledge.KnowledgeResponse;
import com.vettyou.knowledge.KnowledgeService;
import com.vettyou.tailor.RequirementItem;
import com.vettyou.tailor.TailorRun;
import com.vettyou.tailor.TailorRunRepository;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Asks about partial and missing requirements and stores the reply in the person's record, in their own words. A
 * theoretical answer is kept but does not count as experience. The same API image serves this. No extra process role.
 */
@Service
public class InterviewService {

	private static final TypeReference<List<RequirementItem>> REQUIREMENTS = new TypeReference<>() {
	};

	private static final TypeReference<List<com.vettyou.tailor.RequirementMatch>> MATCHES = new TypeReference<>() {
	};

	private final JobService jobs;

	private final InterviewQuestionRepository questions;

	private final TailorRunRepository runs;

	private final KnowledgeService knowledge;

	private final KnowledgeEntryRepository entries;

	private final JsonMapper json;

	public InterviewService(JobService jobs, InterviewQuestionRepository questions, TailorRunRepository runs,
			KnowledgeService knowledge, KnowledgeEntryRepository entries, JsonMapper json) {
		this.jobs = jobs;
		this.questions = questions;
		this.runs = runs;
		this.knowledge = knowledge;
		this.entries = entries;
		this.json = json;
	}

	@Transactional(readOnly = true)
	public List<InterviewQuestionResponse> list(UUID userId, UUID postingId) {
		jobs.requireOwned(userId, postingId);
		return responses(userId, questions.findByUserIdAndPostingIdOrderByCreatedAtAsc(userId, postingId));
	}

	@Transactional
	public List<InterviewQuestionResponse> open(UUID userId, UUID postingId) {
		var posting = jobs.get(userId, postingId);
		List<InterviewQuestions.Ask> tailor = runs.findFirstByUserIdAndPostingIdOrderByCreatedAtDesc(userId, postingId)
			.map(this::tailorAsks)
			.orElse(List.of());
		List<InterviewQuestions.Ask> asks = InterviewQuestions.combine(tailor,
				InterviewQuestions.fromJob(posting.requirements()));
		Map<String, InterviewQuestion> saved = new LinkedHashMap<>();
		for (InterviewQuestion row : questions.findByUserIdAndPostingIdOrderByCreatedAtAsc(userId, postingId)) {
			saved.put(row.getRequirementId(), row);
		}
		for (InterviewQuestions.Ask ask : asks) {
			InterviewQuestion row = saved.get(ask.requirementId());
			if (row == null) {
				saved.put(ask.requirementId(), questions.save(InterviewQuestion.open(userId, postingId, ask)));
			}
			else if (InterviewQuestion.OPEN.equals(row.getStatus())) {
				row.apply(ask);
			}
		}
		return responses(userId, questions.findByUserIdAndPostingIdOrderByCreatedAtAsc(userId, postingId));
	}

	@Transactional
	public InterviewQuestionResponse answer(UUID userId, UUID postingId, UUID questionId, InterviewAnswerRequest request) {
		jobs.requireOwned(userId, postingId);
		InterviewQuestion row = owned(userId, postingId, questionId);
		if (!InterviewQuestion.OPEN.equals(row.getStatus())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This question already has an answer.");
		}
		String title = row.getRequirementText();
		if (title.length() > 160) {
			title = title.substring(0, 160).strip();
		}
		KnowledgeResponse saved = knowledge.create(userId, new KnowledgeRequest("interview", "", title, null, null,
				request.originalText(), "", request.setting()));
		row.answer(request.setting(), saved.id());
		return InterviewQuestionResponse.from(row, saved.status());
	}

	@Transactional
	public InterviewQuestionResponse dismiss(UUID userId, UUID postingId, UUID questionId) {
		jobs.requireOwned(userId, postingId);
		InterviewQuestion row = owned(userId, postingId, questionId);
		if (InterviewQuestion.ANSWERED.equals(row.getStatus())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "An answered question keeps its answer.");
		}
		row.dismiss();
		return InterviewQuestionResponse.from(row, null);
	}

	private List<InterviewQuestions.Ask> tailorAsks(TailorRun run) {
		return InterviewQuestions.fromTailor(read(run.getAnalysis(), REQUIREMENTS), read(run.getMatches(), MATCHES));
	}

	private <T> List<T> read(String text, TypeReference<List<T>> type) {
		if (text == null || text.isBlank()) {
			return List.of();
		}
		return json.readValue(text, type);
	}

	private InterviewQuestion owned(UUID userId, UUID postingId, UUID questionId) {
		InterviewQuestion row = questions.findByIdAndUserId(questionId, userId).orElseThrow(NotFoundException::new);
		if (!row.getPostingId().equals(postingId)) {
			throw new NotFoundException();
		}
		return row;
	}

	private List<InterviewQuestionResponse> responses(UUID userId, List<InterviewQuestion> rows) {
		return rows.stream().map(row -> InterviewQuestionResponse.from(row, statusOf(userId, row.getKnowledgeEntryId()))).toList();
	}

	private String statusOf(UUID userId, UUID entryId) {
		if (entryId == null) {
			return null;
		}
		return entries.findByIdAndUserId(entryId, userId).map(KnowledgeEntry::getStatus).orElse(null);
	}

}
