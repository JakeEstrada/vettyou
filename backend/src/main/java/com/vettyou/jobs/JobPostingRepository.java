package com.vettyou.jobs;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface JobPostingRepository extends JpaRepository<JobPosting, UUID> {

	List<JobPosting> findByUserIdOrderByCreatedAtDesc(UUID userId);

	Optional<JobPosting> findByIdAndUserId(UUID id, UUID userId);

	List<JobPosting> findByStatusIn(Collection<String> statuses);

	long countByUserIdAndStatusIn(UUID userId, Collection<String> statuses);

	Optional<JobPosting> findFirstByUserIdAndCanonicalUrlAndContentHash(UUID userId, String canonicalUrl,
			String contentHash);

	@Query("select coalesce(max(posting.postingVersion), 0) from JobPosting posting where posting.userId = ?1 and posting.canonicalUrl = ?2")
	int maxPostingVersion(UUID userId, String canonicalUrl);

}
