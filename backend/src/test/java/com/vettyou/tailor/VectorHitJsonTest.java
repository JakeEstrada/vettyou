package com.vettyou.tailor;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class VectorHitJsonTest {

	@Test
	void savedJsonWithoutAReasonStillReads() {
		VectorHit hit = JsonMapper.builder().build().readValue(
				"{\"requirementId\":\"R1\",\"sourceId\":\"E1\",\"text\":\"Cared for patients.\",\"distance\":0.2}",
				VectorHit.class);
		assertThat(hit.reason()).isEmpty();
		assertThat(hit.distance()).isEqualTo(0.2);
	}

}
