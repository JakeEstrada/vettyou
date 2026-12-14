package com.vettyou.tailor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TailorRunRepository extends JpaRepository<TailorRun, UUID> {

	Optional<TailorRun> findByIdAndUserId(UUID id, UUID userId);

	Optional<TailorRun> findFirstByUserIdAndPostingIdOrderByCreatedAtDesc(UUID userId, UUID postingId);

	List<TailorRun> findByStatusIn(Collection<String> statuses);

}
