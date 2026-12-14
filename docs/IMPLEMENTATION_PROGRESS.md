# Implementation progress

Last updated: 2026-12-14. Another session should read this file, `IMPLEMENTATION_ROADMAP.md`, and `CURRENT_ARCHITECTURE.md` before editing.

## Status

| Phase | State | Notes |
| --- | --- | --- |
| Tenant isolation audit | Done | Records, embeddings, and prompts are scoped by the signed-in account. The public landing no longer uses a real person's resume. `TenantIsolationTest` covers a nurse and a welder. |
| Audit and design docs | Done | `CURRENT_ARCHITECTURE.md`, `IMPLEMENTATION_ROADMAP.md`, `SYSTEM_DESIGN.md`, `ENGINEERING_EXPERIENCE.md` |
| 1 Knowledge base | Done | V15 knowledge entries, V16 project setting, resume lines as candidates, and `/api/v1/review`. |
| 2 Hybrid retrieval | Done for this slice | Reason is on the hit. Kind and setting filters stay inside the caller's lines. Exact-channel fixture precision 1, recall 5/6. |
| 3 Harness stages | Done for the stages that already run | Named Java stages wrap the existing calls. No interview stage. |
| 4 Interview | Not started | |
| 5 Compatibility score | Calculator only | `compat-1` is tested and is not the number on the page. `MatchScorer` and `TailorScore` are unchanged. |
| 6 Application dashboard | Snapshot and counts | V21. The first time status is applied, the resume version, score, and cover letter stay fixed. Summary counts leave unanswered out of the rejection rate. Industry, category, and technology charts are not built. |
| 7 Learning roadmap | Done for marks | V22. Gaps are ranked from this account's postings. A mark is not evidence. |
| 8 AI observability | Not started | |
| 9 Evaluation report | Not started | Existing scripted tests still stand. |
| 4 Interview | Done | V20. Partial and missing requirements become candidate knowledge. An answer does not change the score. Theoretical stays out of the evidence index. |
| 10 Queue | Done for claim, roles, and capacity | V18 and V19. Default role `all`. Capacity page is operator-only. The tuned image peaked at 278 MB on a 512 MB cap. |
| 11 Email | Not started beyond ADR 0006 | Do not connect a real mailbox until that person supplies a password out of band. |
| 12 ML readiness | Not started | Document only when reached. Do not train a model. |
| 13 Production Kubernetes | Proposed, not migrated | ADR 0009 is the Render split. ADR 0010 is a shared cluster and does not accept it. Render stays the host. |
| 14 Engineering notes | Started | Extend the design docs as phases land. |

## Phase 1

- Migration `V16__project_setting.sql`. A project is `professional`, `academic`, or `personal`. Academic and personal labels are carried on evidence lines. They are not employment.
- A resume import stores sentences of at least six words as `candidate` knowledge entries when that sentence is not already saved. A second import of the same sentence adds nothing.
- `GET /api/v1/review` lists this account's candidate README claims and knowledge entries. Approve and reject stay on the existing decision endpoints.
- `ReviewIsolationTest` covers a nurse and a welder.

## Phase 2 slice that is running

- Migration `V17__evidence_line_search.sql` adds an English `tsvector` on each embedding row.
- `HybridRetrieval` fuses exact tokens, that word search, and pgvector. `AgentHarness` calls it. Java is not JavaScript. C is not C++ or C#. A hit must belong to the caller and to the lines passed in.
- Thresholds: `vettyou.retrieval.rrf-k` (60) and `vettyou.retrieval.limit` (5). Vector distance still drops above 0.5 inside `EvidenceVectorStore`.
- The fused reason is not yet a field on the stored hit. The prompt says `exact-or-word` or a cosine distance. Nearness is still not proof.

## Knowledge entries, already shipped

- Migration `V15__knowledge_entries.sql`. Do not edit it. Later migrations are V16 through V20. The next new one is V21.
- `POST/GET/PUT/DELETE /api/v1/knowledge` and `POST /api/v1/knowledge/{id}/decision`.
- New text is `candidate`. Approving a `rejected` row returns 409 until the text changes. A text change returns the row to `candidate` and deletes embedding hashes for the old words.
- Approved rows are loaded by `LibraryLoader` and numbered by `EvidenceIndex` with kind `knowledge`. Candidates and rejected rows are not.
- Technology names come from the text. `JavaScript` is not stored as `Java`. `C++` and `C#` are not stored as `C`.
- `evidence_embeddings` gained `source_id`, `embedding_model`, and `embedding_version` (`1`). A tailor retrieval deletes hashes that are no longer in the current line list.
- Angular page at `/knowledge`, nav label Record.

## Phase 2 still to do

- Return the fused reason on the hit, not only `exact-or-word` or a distance.
- Metadata filters beyond the owner and the current line list.
- A checked-in evaluation file with precision and recall. The token cases live in `ExactTokensTest` today.

## Tests

- `ReviewIsolationTest`, `ResumeLinesTest`, `HybridRetrievalTest`, `ExactTokensTest`, and `HybridRankerTest` passed on `pgvector/pgvector:pg16`.
- `TechnologyNamesTest` passed.
- `KnowledgeIntegrationTest` passed on `pgvector/pgvector:pg16` (ownership, rejected stays rejected, text edit returns to candidate, Java versus JavaScript, delete removes the embedding). `EvidenceIndexTest` and `TailorWorkflowTest` passed in the same earlier run.
- `knowledge-page.spec.ts`: 1 passed.
- The Record page was opened at `http://127.0.0.1:4200/knowledge` against a temporary API on port 8080, not Neon. That stand-in should be stopped after the check. Starting the real API applies V15 to whatever database `SPRING_DATASOURCE_URL` points at.

## Do not

- Edit V1–V23.
- Add Pinecone, LangChain, Redis, Kafka, or a second language.
- Boot the API against Neon to try a migration. A boot applies every unapplied file. V21–V23 rollback is `docs/V21_V23_RECOVERY.md`. V19 rollback is `docs/V19_RECOVERY.md`.
- Buy a Render instance. The tuned image fit the free 512 MB cap, and the same cap is what the $7 plan provides. See `docs/RENDER_CAPACITY.md`.
- Apply `deploy/kubernetes/` or set `VETTYOU_ROLE` on Render before ADR 0009 or ADR 0010 is accepted.
- Create a paid cluster, or a `liminal-platform` repository, before the cost gates in ADR 0010 are true.
- Describe Phase 9, Phase 11, or Phase 13 as built. Phase 12 is a document only (`docs/ML_READINESS.md`). Do not train a model.

## Next smallest step

Phase 9 fixture report. V21–V23 are in the repo. The next migration is V24. Do not edit V1–V23. Do not buy Render capacity. Rollback for V21–V23 is `docs/V21_V23_RECOVERY.md`.
