package com.vettyou.knowledge;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.vettyou.common.InvalidFieldsException;
import com.vettyou.common.LineText;
import com.vettyou.common.NotFoundException;
import com.vettyou.tailor.EvidenceVectorStore;

@Service
public class KnowledgeService {

	private final KnowledgeEntryRepository entries;

	private final EvidenceVectorStore vectors;

	public KnowledgeService(KnowledgeEntryRepository entries, EvidenceVectorStore vectors) {
		this.entries = entries;
		this.vectors = vectors;
	}

	@Transactional(readOnly = true)
	public List<KnowledgeResponse> list(UUID userId) {
		return entries.findByUserIdOrderByUpdatedAtDesc(userId).stream().map(KnowledgeResponse::from).toList();
	}

	@Transactional(readOnly = true)
	public boolean existsHash(UUID userId, String contentHash) {
		return entries.existsByUserIdAndContentHash(userId, contentHash);
	}

	@Transactional(readOnly = true)
	public List<KnowledgeResponse> approved(UUID userId) {
		return entries.findByUserIdAndStatusOrderByUpdatedAtDesc(userId, KnowledgeEntry.APPROVED)
			.stream()
			.map(KnowledgeResponse::from)
			.toList();
	}

	@Transactional
	public KnowledgeResponse create(UUID userId, KnowledgeRequest request) {
		Prepared prepared = prepare(request);
		return KnowledgeResponse.from(entries.save(
				KnowledgeEntry.create(userId, request, prepared.normalized(), prepared.technologies(), prepared.hash())));
	}

	@Transactional
	public KnowledgeResponse update(UUID userId, UUID id, KnowledgeRequest request) {
		KnowledgeEntry entry = owned(userId, id);
		Prepared prepared = prepare(request);
		boolean textChanged = !prepared.normalized().equals(entry.getNormalizedText());
		if (textChanged) {
			forget(userId, entry);
		}
		String status = textChanged ? KnowledgeEntry.CANDIDATE : entry.getStatus();
		entry.apply(request, prepared.normalized(), prepared.technologies(), prepared.hash(), status);
		return KnowledgeResponse.from(entries.save(entry));
	}

	@Transactional
	public KnowledgeResponse decide(UUID userId, UUID id, String decision) {
		KnowledgeEntry entry = owned(userId, id);
		if (KnowledgeEntry.REJECTED.equals(entry.getStatus()) && KnowledgeEntry.APPROVED.equals(decision)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Rejected evidence stays rejected until its text changes.");
		}
		if (KnowledgeEntry.APPROVED.equals(entry.getStatus()) && !KnowledgeEntry.APPROVED.equals(decision)) {
			forget(userId, entry);
		}
		entry.decide(decision);
		return KnowledgeResponse.from(entries.save(entry));
	}

	@Transactional
	public void delete(UUID userId, UUID id) {
		KnowledgeEntry entry = owned(userId, id);
		forget(userId, entry);
		entries.delete(entry);
	}

	private KnowledgeEntry owned(UUID userId, UUID id) {
		return entries.findByIdAndUserId(id, userId).orElseThrow(NotFoundException::new);
	}

	private void forget(UUID userId, KnowledgeEntry entry) {
		vectors.forget(userId, entry.getContentHash());
		for (String raw : entry.getOriginalText().split("\\R")) {
			String line = LineText.normalize(raw);
			if (!line.isEmpty()) {
				vectors.forget(userId, LineText.sha256(line));
			}
		}
	}

	private static Prepared prepare(KnowledgeRequest request) {
		if (request.startDate() != null && request.endDate() != null && request.endDate().isBefore(request.startDate())) {
			throw new InvalidFieldsException("endDate", "End date must be on or after the start date.");
		}
		if ("interview".equals(request.sourceType()) && (request.setting() == null || request.setting().isBlank())) {
			throw new InvalidFieldsException("setting", "Choose professional, academic, personal, or theoretical.");
		}
		String normalized = LineText.normalize(request.originalText());
		if (!"skill".equals(request.sourceType()) && normalized.split(" ").length < 2) {
			throw new InvalidFieldsException("originalText", "Write at least a short sentence, not a single word.");
		}
		String technologies = TechnologyNames.join(TechnologyNames.from(request.originalText(), request.technologies()));
		return new Prepared(normalized, technologies, LineText.sha256(normalized));
	}

	private record Prepared(String normalized, String technologies, String hash) {
	}

}
