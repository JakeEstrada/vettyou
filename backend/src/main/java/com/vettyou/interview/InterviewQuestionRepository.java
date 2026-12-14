package com.vettyou.interview;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface InterviewQuestionRepository extends JpaRepository<InterviewQuestion, UUID> {

	List<InterviewQuestion> findByUserIdAndPostingIdOrderByCreatedAtAsc(UUID userId, UUID postingId);

	Optional<InterviewQuestion> findByIdAndUserId(UUID id, UUID userId);

}
