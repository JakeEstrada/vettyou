package com.vettyou.knowledge;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface KnowledgeEntryRepository extends JpaRepository<KnowledgeEntry, UUID> {

	List<KnowledgeEntry> findByUserIdOrderByUpdatedAtDesc(UUID userId);

	Optional<KnowledgeEntry> findByIdAndUserId(UUID id, UUID userId);

	List<KnowledgeEntry> findByUserIdAndStatusOrderByUpdatedAtDesc(UUID userId, String status);

	boolean existsByUserIdAndContentHash(UUID userId, String contentHash);

}
