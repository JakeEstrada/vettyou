package com.vettyou.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Loads curated guidance text on startup. Embeddings wait until a Limmy turn needs them. */
@Component
public class GuidanceSeedRunner implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(GuidanceSeedRunner.class);

	private final GuidanceLibrary guidance;

	public GuidanceSeedRunner(GuidanceLibrary guidance) {
		this.guidance = guidance;
	}

	@Override
	public void run(ApplicationArguments args) {
		try {
			int inserted = guidance.ensureSeeded();
			if (inserted > 0) {
				log.info("Guidance library ready with {} new chunks", inserted);
			}
		}
		catch (RuntimeException ex) {
			log.warn("Guidance seed skipped: {}", ex.getMessage());
		}
	}

}
