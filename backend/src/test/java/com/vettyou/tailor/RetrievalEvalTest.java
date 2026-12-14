package com.vettyou.tailor;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.vettyou.matching.SourceLine;
import com.vettyou.tailor.HybridRanker.Item;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Checked-in exact-channel cases. The counts are computed from the file, not from a live model. */
class RetrievalEvalTest {

	private final JsonMapper json = JsonMapper.builder().build();

	@Test
	void exactChannelMatchesTheLabeledCases() throws Exception {
		JsonNode root;
		try (InputStream in = getClass().getResourceAsStream("/retrieval/exact-cases.json")) {
			root = json.readTree(in);
		}
		int truePositives = 0;
		int falsePositives = 0;
		int falseNegatives = 0;
		for (JsonNode item : root.path("cases")) {
			List<SourceLine> lines = new ArrayList<>();
			Set<String> relevant = new HashSet<>();
			List<String> expect = new ArrayList<>();
			for (JsonNode line : item.path("lines")) {
				lines.add(new SourceLine(line.path("id").asString(), "job", "Sample", "Role", "", line.path("text").asString(),
						false));
				if (line.path("relevant").asBoolean()) {
					relevant.add(line.path("id").asString());
				}
			}
			item.path("expect").forEach(id -> expect.add(id.asString()));
			List<String> retrieved = ExactChannel.matches(item.path("query").asString(), lines).stream().map(Item::id).toList();
			assertThat(retrieved).containsExactlyElementsOf(expect);
			Set<String> got = new HashSet<>(retrieved);
			for (String id : got) {
				if (relevant.contains(id)) {
					truePositives++;
				}
				else {
					falsePositives++;
				}
			}
			for (String id : relevant) {
				if (!got.contains(id)) {
					falseNegatives++;
				}
			}
		}
		assertThat(falsePositives).isZero();
		assertThat(truePositives).isEqualTo(5);
		assertThat(falseNegatives).isEqualTo(1);
		double precision = truePositives / (double) (truePositives + falsePositives);
		double recall = truePositives / (double) (truePositives + falseNegatives);
		assertThat(precision).isEqualTo(1d);
		assertThat(recall).isEqualTo(5d / 6d);
	}

}
