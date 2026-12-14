package com.vettyou.ai;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AiRunRepository extends JpaRepository<AiRun, UUID> {

	List<AiRun> findTop20ByOrderByCreatedAtDesc();

}
