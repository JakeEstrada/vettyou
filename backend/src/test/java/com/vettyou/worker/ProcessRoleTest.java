package com.vettyou.worker;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ProcessRoleTest {

	@Test
	void eachRoleClaimsOnlyItsOwnKinds() {
		assertThat(new ProcessRole("all").inline()).isTrue();
		assertThat(new ProcessRole("all").kinds()).isEmpty();
		assertThat(new ProcessRole("api").enqueues()).isTrue();
		assertThat(new ProcessRole("api").polls()).isFalse();

		assertThat(new ProcessRole("Resume").kinds()).containsExactlyInAnyOrder("tailor-match", "tailor-write",
				"tailor-review");
		assertThat(new ProcessRole("documents").kinds()).containsExactly("job-read");
		assertThat(new ProcessRole("embeddings").kinds()).containsExactly("embed");
		assertThat(new ProcessRole("mail").kinds()).containsExactly("mail-sync");
		assertThat(new ProcessRole("analytics").kinds()).containsExactly("analytics");
		assertThat(new ProcessRole("eval").kinds()).containsExactly("eval");
		assertThat(new ProcessRole("worker").kinds()).containsExactlyInAnyOrderElementsOf(WorkKinds.EXECUTABLE);
		assertThat(new ProcessRole("worker").kinds()).doesNotContain("embed", "mail-sync", "analytics", "eval");

		assertThat(new ProcessRole("nope").role()).isEqualTo("all");
		assertThat(ProcessRole.polls("documents")).isTrue();
		assertThat(ProcessRole.polls("ALL")).isFalse();
	}

}
