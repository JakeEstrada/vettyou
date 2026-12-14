package com.vettyou.tailor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.vettyou.tailor.HybridRanker.Item;

class HybridRankerTest {

	@Test
	void aLineFoundByTwoChannelsRanksAboveALineFoundOnce() {
		Item sharedWords = new Item("E1", "Cared for assigned patients.", "word match", -1);
		Item sharedNear = new Item("E1", "Cared for assigned patients.", "nearby wording", 0.2);
		Item once = new Item("E2", "Taught a new nurse the unit routine.", "nearby wording", 0.4);
		List<Item> fused = HybridRanker.fuse(List.of(List.of(sharedWords), List.of(sharedNear, once)), 60, 5);

		assertThat(fused).extracting(Item::text).containsExactly("Cared for assigned patients.",
				"Taught a new nurse the unit routine.");
		assertThat(fused.get(0).reason()).contains("word match").contains("nearby wording");
		assertThat(fused.get(0).distance()).isEqualTo(0.2);
	}

}
