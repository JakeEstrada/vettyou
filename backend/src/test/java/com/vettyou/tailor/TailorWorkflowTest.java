package com.vettyou.tailor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.vettyou.ai.OpenAiClient;
import com.vettyou.matching.SourceLine;

import tools.jackson.databind.json.JsonMapper;

class TailorWorkflowTest {

	private static final String POSTING = """
			Search Engineer at Northwind
			Required: Build semantic search for the catalog
			Required: Elasticsearch experience
			Required: Python or Java
			Preferred: Write design docs for the team
			""";

	private static final SourceLine SEARCH = new SourceLine("E1", "job", "Northwind", "Search Engineer",
			"2020-01 to present", "Built a semantic search feature for the product catalog.", false);

	private static final SourceLine DOCS = new SourceLine("E2", "job", "Northwind", "Search Engineer",
			"2020-01 to present", "Wrote design docs for the team before each release.", false);

	private static final RequirementItem SEMANTIC = new RequirementItem("R1", "required",
			"Build semantic search for the catalog", "Build semantic search for the catalog");

	private static final RequirementItem ELASTIC = new RequirementItem("R2", "required", "Elasticsearch experience",
			"Elasticsearch experience");

	private static final RequirementItem PYTHON_OR_JAVA = new RequirementItem("R3", "required", "Python or Java",
			"Python or Java");

	private static final RequirementItem DOCS_REQ = new RequirementItem("R4", "preferred",
			"Write design docs for the team", "Write design docs for the team");

	@Test
	void differentWordingMatchesNamedToolStaysAGapAndAnOmissionIsRevised() {
		List<RequirementItem> requirements = List.of(SEMANTIC, ELASTIC, PYTHON_OR_JAVA, DOCS_REQ);
		List<RequirementMatch> matches = List.of(
				new RequirementMatch("R1", "supported", "The catalog search line is the same work, in other words.",
						List.of(new CitedLine("E1", SEARCH.text()))),
				new RequirementMatch("R2", "missing", "No line names Elasticsearch.", List.of()),
				new RequirementMatch("R3", "missing", "Neither language is in the record.", List.of()),
				new RequirementMatch("R4", "supported", "The design-doc line is the preferred qualification.",
						List.of(new CitedLine("E2", DOCS.text()))));
		AtomicInteger writes = new AtomicInteger();
		AtomicInteger rematches = new AtomicInteger();
		TailorAgents agents = new TailorAgents() {
			@Override
			public List<RequirementItem> analyze(String posting) {
				return requirements;
			}

			@Override
			public List<RequirementMatch> match(String posting, List<RequirementItem> reqs, List<SourceLine> lines) {
				rematches.incrementAndGet();
				return matches;
			}

			@Override
			public List<DraftBullet> write(List<RequirementItem> reqs, List<RequirementMatch> current,
					List<SourceLine> lines, List<Finding> feedback) {
				writes.incrementAndGet();
				DraftBullet search = bullet("Built a semantic search feature for the product catalog.", List.of("E1"));
				if (feedback.isEmpty()) {
					return List.of(search, bullet("Ran Elasticsearch clusters for the catalog.", List.of("E1")));
				}
				assertThat(feedback).anyMatch(finding -> finding.kind().equals("omitted") && finding.requirementId().equals("R4"));
				assertThat(feedback).anyMatch(finding -> finding.kind().equals("unsupported"));
				return List.of(search, bullet("Wrote design docs for the team before each release.", List.of("E2")));
			}

			@Override
			public Review review(String posting, List<RequirementItem> reqs, List<RequirementMatch> current,
					List<SourceLine> lines, List<DraftBullet> bullets) {
				boolean claimsElastic = bullets.stream().anyMatch(bullet -> bullet.text().contains("Elasticsearch"));
				boolean hasDocs = bullets.stream().anyMatch(bullet -> bullet.sourceIds().contains("E2"));
				List<Finding> findings = new ArrayList<>();
				if (claimsElastic) {
					findings.add(new Finding("F1", "unsupported", "B2", "R2", List.of(),
							"Remove Elasticsearch. The cited line does not name it."));
				}
				if (!hasDocs) {
					findings.add(new Finding("F2", "omitted", "", "R4", List.of("E2"),
							"Add the design-doc line. The record already supports it."));
				}
				return new Review(findings, false);
			}
		};

		TailorWorkflow.MatchStage stage = new TailorWorkflow(agents).match(POSTING, List.of(SEARCH, DOCS));
		assertThat(stage.requirements()).extracting(RequirementItem::text).containsExactly(
				"Build semantic search for the catalog", "Elasticsearch experience", "Python or Java",
				"Write design docs for the team");
		assertThat(stage.matches()).filteredOn(match -> match.requirementId().equals("R1"))
			.allMatch(match -> match.support().equals("supported") && match.evidence().get(0).text().equals(SEARCH.text()));
		assertThat(stage.matches()).filteredOn(match -> match.requirementId().equals("R2"))
			.allMatch(match -> match.support().equals("missing") && match.evidence().isEmpty());

		TailorWorkflow.WriteResult written = new TailorWorkflow(agents).write(POSTING, stage.requirements(),
				stage.matches(), List.of(SEARCH, DOCS));

		assertThat(written.versions()).hasSize(2);
		assertThat(writes).hasValue(2);
		assertThat(rematches).hasValue(1);
		Scoreboard records = written.versions().get(0).records();
		assertThat(records.required().earned()).isEqualTo(1);
		assertThat(records.required().possible()).isEqualTo(3);
		assertThat(records.required().supported()).isEqualTo(1);
		assertThat(records.required().missing()).isEqualTo(2);
		assertThat(records.preferred().earned()).isEqualTo(1);
		assertThat(records.preferred().possible()).isEqualTo(1);
		Scoreboard firstDraft = written.versions().get(0).draft();
		assertThat(firstDraft.required().earned()).isEqualTo(1);
		assertThat(firstDraft.preferred().earned()).isEqualTo(0);
		Scoreboard revised = written.versions().get(1).draft();
		assertThat(revised.required().earned()).isEqualTo(1);
		assertThat(revised.preferred().earned()).isEqualTo(1);
		assertThat(written.versions().get(1).review().findings()).isEmpty();
	}

	@Test
	void anUnsupportedClaimEarnsNothingAndARepeatedLineDoesNotDoubleTheScore() {
		RequirementItem requirement = SEMANTIC;
		RequirementMatch match = new RequirementMatch("R1", "supported", "Shown.",
				List.of(new CitedLine("E1", SEARCH.text())));
		DraftBullet bullet = new DraftBullet("B1", "Northwind", "Search Engineer", "2020-01 to present",
				"Built a semantic search feature for the product catalog.", List.of("E1"));
		Finding unsupported = new Finding("F1", "unsupported", "B1", "R1", List.of("E1"), "Do not claim this.");
		Scoreboard blocked = TailorScore.draft(List.of(requirement), List.of(match), List.of(bullet, bullet),
				List.of(unsupported));
		assertThat(blocked.required().earned()).isEqualTo(0);
		assertThat(TailorScore.records(List.of(requirement), List.of(match)).required().earned()).isEqualTo(1);
		Scoreboard shownTwice = TailorScore.draft(List.of(requirement), List.of(match), List.of(bullet, bullet),
				List.of());
		assertThat(shownTwice.required().earned()).isEqualTo(1);
		assertThat(shownTwice.required().possible()).isEqualTo(1);
		assertThat(TailorScore.records(List.of(requirement), List.of(match)).preferred().applicable()).isFalse();
	}

	@Test
	void checksKeepOneAlternativeDropForeignQuotesAndRejectInventedNumbers() {
		List<RequirementItem> items = TailorChecks.requirements(List.of(
				new TailorChecks.RawRequirement("required", "Python or Java", "Python or Java"),
				new TailorChecks.RawRequirement("required", "Rust", "Rust")), POSTING);
		assertThat(items).extracting(RequirementItem::text).containsExactly("Python or Java");

		List<DraftBullet> ok = TailorChecks.bullets(List.of(new TailorChecks.RawBullet("Northwind", "Search Engineer",
				"2020-01 to present", "Built a semantic search feature for the product catalog.", List.of("E1"))),
				List.of(SEARCH));
		assertThat(ok).hasSize(1);
		assertThatThrownBy(() -> TailorChecks.bullets(List.of(new TailorChecks.RawBullet("Northwind", "Search Engineer",
				"2020-01 to present", "Built search used by 40 teams.", List.of("E1"))), List.of(SEARCH)))
			.isInstanceOf(TailorInvalid.class);
		assertThatThrownBy(() -> TailorChecks.bullets(List.of(new TailorChecks.RawBullet("Other", "Search Engineer",
				"2020-01 to present", "Built a semantic search feature for the product catalog.", List.of("E1"))),
				List.of(SEARCH)))
			.isInstanceOf(TailorInvalid.class);
	}

	@Test
	void aPartialRequirementIsHalfAPoint() {
		RequirementMatch partial = new RequirementMatch("R1", "partial", "Related.",
				List.of(new CitedLine("E1", SEARCH.text())));
		Coverage required = TailorScore.records(List.of(SEMANTIC), List.of(partial)).required();
		assertThat(required.earned()).isEqualTo(0.5);
		assertThat(required.partial()).isEqualTo(1);
		assertThat(required.possible()).isEqualTo(1);
	}

	@Test
	void anInvalidAnalysisIsRetriedWithoutANewRun() {
		OpenAiClient ai = mock(OpenAiClient.class);
		JsonMapper json = JsonMapper.builder().build();
		when(ai.structured(anyString(), anyString(), eq("job_analysis"), any())).thenReturn(json.readTree("""
				{"requirements":[{"group":"required","text":"Rust","quote":"Rust"}]}
				""")).thenReturn(json.readTree("""
				{"requirements":[{"group":"required","text":"Python or Java","quote":"Python or Java"}]}
				"""));
		List<RequirementItem> items = new OpenAiTailorAgents(ai, json).analyze(POSTING);
		assertThat(items).extracting(RequirementItem::text).containsExactly("Python or Java");
		verify(ai, times(2)).structured(anyString(), anyString(), eq("job_analysis"), any());
	}

	private static DraftBullet bullet(String text, List<String> sources) {
		return new DraftBullet("B?", "Northwind", "Search Engineer", "2020-01 to present", text, sources);
	}

}
