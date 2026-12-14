package com.vettyou.evidence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vettyou.knowledge.KnowledgeEntry;
import com.vettyou.knowledge.KnowledgeEntryRepository;
import com.vettyou.projects.ProjectService;
import com.vettyou.projects.ProjectSummary;

@Service
public class ReviewService {

	private final EvidenceClaimRepository claims;

	private final KnowledgeEntryRepository knowledge;

	private final ProjectService projects;

	public ReviewService(EvidenceClaimRepository claims, KnowledgeEntryRepository knowledge, ProjectService projects) {
		this.claims = claims;
		this.knowledge = knowledge;
		this.projects = projects;
	}

	@Transactional(readOnly = true)
	public List<ReviewItem> pending(UUID userId) {
		Map<UUID, String> names = projects.list(userId).stream()
			.collect(Collectors.toMap(ProjectSummary::id, ProjectSummary::name));
		List<ReviewItem> items = new ArrayList<>();
		for (EvidenceClaim claim : claims.findByUserIdAndStatusOrderByCreatedAtAsc(userId, EvidenceClaim.CANDIDATE)) {
			String project = names.getOrDefault(claim.getProjectId(), "Project");
			String detail = claim.isPlanned() ? project + " · planned" : project;
			items.add(new ReviewItem("claim", claim.getId(), claim.getName(), claim.getQuote(), detail));
		}
		for (KnowledgeEntry entry : knowledge.findByUserIdAndStatusOrderByUpdatedAtDesc(userId, KnowledgeEntry.CANDIDATE)) {
			String label = entry.getTitle().isBlank() ? entry.getSourceType() : entry.getTitle();
			String detail = entry.getSetting() == null || entry.getSetting().isBlank()
					? entry.getSourceType()
					: entry.getSourceType() + " · " + entry.getSetting();
			items.add(new ReviewItem("knowledge", entry.getId(), label, entry.getOriginalText(), detail));
		}
		return items;
	}

}
