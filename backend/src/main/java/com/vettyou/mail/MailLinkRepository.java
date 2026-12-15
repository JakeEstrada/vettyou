package com.vettyou.mail;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface MailLinkRepository extends JpaRepository<MailLink, UUID> {

	List<MailLink> findByUserIdAndApplicationId(UUID userId, UUID applicationId);

	void deleteByUserId(UUID userId);

}
