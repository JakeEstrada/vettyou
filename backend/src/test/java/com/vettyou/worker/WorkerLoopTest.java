package com.vettyou.worker;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WorkerLoopTest {

	@Test
	void closeStopsNewWorkAndTheCapHolds() {
		WorkerLoop loop = new WorkerLoop(2);
		assertThat(loop.accepting()).isTrue();
		loop.begin();
		loop.begin();
		assertThat(loop.accepting()).isFalse();
		loop.end();
		assertThat(loop.accepting()).isTrue();
		loop.close();
		assertThat(loop.accepting()).isFalse();
		assertThat(new WorkerLoop(0).concurrency()).isEqualTo(1);
		assertThat(new WorkerLoop(40).concurrency()).isEqualTo(8);
	}

}
