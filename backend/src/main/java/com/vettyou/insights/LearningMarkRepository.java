package com.vettyou.insights;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LearningMarkRepository extends JpaRepository<LearningMark, UUID> {

	Optional<LearningMark> findByUserIdAndSkillKeyAndImportance(UUID userId, String skillKey, String importance);

}
