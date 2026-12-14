package com.vettyou.knowledge;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record KnowledgeDecisionRequest(
		@NotNull(message = "Choose approved or rejected") @Pattern(regexp = "approved|rejected", message = "Choose approved or rejected") String decision) {
}
