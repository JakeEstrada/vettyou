package com.vettyou.ai;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LimmyMessageRepository extends JpaRepository<LimmyMessage, UUID> {

	List<LimmyMessage> findByThreadIdAndUserIdOrderByCreatedAtAsc(UUID threadId, UUID userId);

	void deleteByThreadIdAndUserId(UUID threadId, UUID userId);

}
