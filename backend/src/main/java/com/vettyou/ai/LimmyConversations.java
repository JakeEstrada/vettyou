package com.vettyou.ai;

import java.util.List;
import java.util.UUID;

import com.vettyou.common.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saved Limmy projects and threads for one account. Chats stay on this account and never write the Career Library.
 */
@Service
public class LimmyConversations {

	private final LimmyProjectRepository projects;

	private final LimmyThreadRepository threads;

	private final LimmyMessageRepository messages;

	public LimmyConversations(LimmyProjectRepository projects, LimmyThreadRepository threads,
			LimmyMessageRepository messages) {
		this.projects = projects;
		this.threads = threads;
		this.messages = messages;
	}

	@Transactional(readOnly = true)
	public List<LimmyProjectResponse> listProjects(UUID userId) {
		return projects.findByUserIdOrderByUpdatedAtDesc(userId).stream().map(LimmyProjectResponse::from).toList();
	}

	@Transactional
	public LimmyProjectResponse createProject(UUID userId, String name) {
		LimmyProject project = projects.save(new LimmyProject(userId, name.strip()));
		return LimmyProjectResponse.from(project);
	}

	@Transactional(readOnly = true)
	public List<LimmyThreadSummaryResponse> listThreads(UUID userId, UUID projectId) {
		List<LimmyThread> found;
		if (projectId == null) {
			found = threads.findByUserIdOrderByUpdatedAtDesc(userId);
		}
		else {
			requireProject(userId, projectId);
			found = threads.findByUserIdAndProjectIdOrderByUpdatedAtDesc(userId, projectId);
		}
		return found.stream().map(LimmyThreadSummaryResponse::from).toList();
	}

	@Transactional
	public LimmyThreadSummaryResponse createThread(UUID userId, CreateLimmyThreadRequest request) {
		UUID projectId = request.projectId();
		if (projectId != null) {
			requireProject(userId, projectId);
		}
		String title = request.title() == null || request.title().isBlank() ? "New chat" : request.title().strip();
		LimmyThread thread = threads.save(new LimmyThread(userId, projectId, title));
		return LimmyThreadSummaryResponse.from(thread);
	}

	@Transactional(readOnly = true)
	public LimmyThreadDetailResponse getThread(UUID userId, UUID threadId) {
		LimmyThread thread = requireThread(userId, threadId);
		List<LimmyMessage> turns = messages.findByThreadIdAndUserIdOrderByCreatedAtAsc(threadId, userId);
		return LimmyThreadDetailResponse.from(thread, turns);
	}

	@Transactional
	public void deleteThread(UUID userId, UUID threadId) {
		LimmyThread thread = requireThread(userId, threadId);
		messages.deleteByThreadIdAndUserId(threadId, userId);
		threads.delete(thread);
	}

	@Transactional
	public LimmyThread requireThread(UUID userId, UUID threadId) {
		return threads.findByIdAndUserId(threadId, userId).orElseThrow(NotFoundException::new);
	}

	@Transactional
	public List<LimmyChatRequest.Turn> earlierFor(UUID userId, UUID threadId) {
		List<LimmyMessage> turns = messages.findByThreadIdAndUserIdOrderByCreatedAtAsc(threadId, userId);
		int start = Math.max(0, turns.size() - 8);
		return turns.subList(start, turns.size()).stream()
			.map(message -> new LimmyChatRequest.Turn(message.getFromRole(), message.getBody()))
			.toList();
	}

	@Transactional
	public void appendTurn(UUID userId, LimmyThread thread, String you, String limmy) {
		messages.save(new LimmyMessage(userId, thread.getId(), LimmyMessage.YOU, you));
		messages.save(new LimmyMessage(userId, thread.getId(), LimmyMessage.LIMMY, limmy));
		if ("New chat".equals(thread.getTitle()) && you != null && !you.isBlank()) {
			String title = you.strip();
			if (title.length() > 60) {
				title = title.substring(0, 57).strip() + "…";
			}
			thread.retitle(title);
		}
		thread.touch();
		threads.save(thread);
	}

	private LimmyProject requireProject(UUID userId, UUID projectId) {
		return projects.findByIdAndUserId(projectId, userId).orElseThrow(NotFoundException::new);
	}

}
