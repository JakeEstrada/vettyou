package com.vettyou.ai;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LimmyProjectRepository extends JpaRepository<LimmyProject, UUID> {

	List<LimmyProject> findByUserIdOrderByUpdatedAtDesc(UUID userId);

	Optional<LimmyProject> findByIdAndUserId(UUID id, UUID userId);

	boolean existsByIdAndUserId(UUID id, UUID userId);

}
