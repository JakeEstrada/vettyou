package com.vettyou.tailor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TailorDraftRepository extends JpaRepository<TailorDraft, UUID> {

	List<TailorDraft> findByRunIdAndUserIdOrderByVersionAsc(UUID runId, UUID userId);

	Optional<TailorDraft> findByRunIdAndUserIdAndVersion(UUID runId, UUID userId, int version);

}
