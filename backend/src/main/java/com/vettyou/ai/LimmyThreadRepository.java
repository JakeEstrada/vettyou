package com.vettyou.ai;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LimmyThreadRepository extends JpaRepository<LimmyThread, UUID> {

	List<LimmyThread> findByUserIdOrderByUpdatedAtDesc(UUID userId);

	List<LimmyThread> findByUserIdAndProjectIdOrderByUpdatedAtDesc(UUID userId, UUID projectId);

	List<LimmyThread> findByUserIdAndProjectIdIsNullOrderByUpdatedAtDesc(UUID userId);

	Optional<LimmyThread> findByIdAndUserId(UUID id, UUID userId);

}
