package com.vettyou.ai;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiUsageService {

	private final AiRunRepository runs;

	public AiUsageService(AiRunRepository runs) {
		this.runs = runs;
	}

	@Transactional(readOnly = true)
	public AiUsage usage() {
		List<AiRun> recent = runs.findTop20ByOrderByCreatedAtDesc();
		long calls = 0;
		long failed = 0;
		long prompt = 0;
		long completion = 0;
		long cost = 0;
		boolean priced = false;
		long retries = 0;
		long validation = 0;
		for (AiRun run : runs.findAll()) {
			calls++;
			if ("failed".equals(run.getStatus())) {
				failed++;
			}
			if (run.getPromptTokens() != null) {
				prompt += run.getPromptTokens();
			}
			if (run.getCompletionTokens() != null) {
				completion += run.getCompletionTokens();
			}
			if (run.getEstimatedCostMicros() != null) {
				cost += run.getEstimatedCostMicros();
				priced = true;
			}
			retries += run.getRetries();
			validation += run.getValidationFailures();
		}
		return new AiUsage(ModelPrices.VERSION, AiUsage.NOTE, calls, failed, prompt, completion, priced ? cost : null,
				retries, validation, recent.stream().map(AiUsage.AiRunView::from).toList());
	}

}
