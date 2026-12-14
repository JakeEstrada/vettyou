package com.vettyou.matching;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.vettyou.evidence.ClaimView;
import com.vettyou.knowledge.KnowledgeResponse;
import com.vettyou.profile.EducationResponse;
import com.vettyou.profile.ExperienceText;
import com.vettyou.profile.ProfileResponse;

/** Everything one person has told us, loaded once per request. */
record Library(
		List<ClaimView> claims,
		Map<UUID, String> projectNames,
		List<ExperienceText> jobs,
		List<EducationResponse> schools,
		ProfileResponse profile,
		List<KnowledgeResponse> knowledge,
		Map<UUID, String> projectSettings) {

	Library(List<ClaimView> claims, Map<UUID, String> projectNames, List<ExperienceText> jobs,
			List<EducationResponse> schools, ProfileResponse profile) {
		this(claims, projectNames, jobs, schools, profile, List.of(), Map.of());
	}

	Library(List<ClaimView> claims, Map<UUID, String> projectNames, List<ExperienceText> jobs,
			List<EducationResponse> schools, ProfileResponse profile, List<KnowledgeResponse> knowledge) {
		this(claims, projectNames, jobs, schools, profile, knowledge, Map.of());
	}

	String projectName(UUID projectId) {
		return projectNames.getOrDefault(projectId, "Project");
	}

	/** professional, academic, or personal. Missing rows stay professional. */
	String projectSetting(UUID projectId) {
		return projectSettings.getOrDefault(projectId, "professional");
	}

}
