# Implementation progress

Last updated: 2026-12-14. Another session should read this file, `IMPLEMENTATION_ROADMAP.md`, and `CURRENT_ARCHITECTURE.md` before editing.

## Status

| Phase | State | Notes |
| --- | --- | --- |
| Tenant isolation audit | Done | Records, embeddings, and prompts are scoped by the signed-in account. The public landing no longer uses a real person's resume. `TenantIsolationTest` covers a nurse and a welder. |
| Audit and design docs | Done | `CURRENT_ARCHITECTURE.md`, `IMPLEMENTATION_ROADMAP.md`, `SYSTEM_DESIGN.md`, `ENGINEERING_EXPERIENCE.md` |
| 1 Knowledge base | Partial | V15–V17 and V20. Review lists candidates. Uploaded resumes are not fully split. See `docs/PHASE_AUDIT.md`. |
| 2 Hybrid retrieval | Partial | Exact channel precision 1, recall 5/6. Nearness is not proof. |
| 3 Harness stages | Partial | Named stages wrap the calls that already run. No separate interview stage inside the harness. |
| 4 Interview | Partial | V20 saves a candidate. Approval is the existing review action. It does not rebuild the score by itself. |
| 5 Compatibility score | Partial | `compat-1` is a calculator. The page still shows the tailor coverage number. |
| 6 Application dashboard | Partial | V21 snapshot and summary counts. No industry, category, or technology charts. |
| 7 Learning roadmap | Partial | V22 ranks gaps and stores a mark. A mark is not evidence. |
| 8 AI observability | Partial | V23 metadata, SQL totals, and counts by prompt version. No child step rows and no prompt text. |
| 9 Evaluation report | Partial | Fixture report in `FixtureEvalTest`. Live provider suite is not wired. |
| 10 Queue | Partial | V18–V19 claim, lease, and dead state for resume and document kinds. Embed, mail, analytics, and eval kinds have no handler. |
| 11 Email | Partial | IMAP, confirm-before-status, assessment and scheduling labels, manual correction. No real mailbox. Sync cap is 200. |
| 12 ML readiness | Document only | `docs/ML_READINESS.md`. No model is trained. |
| 13 Production Kubernetes | Deferred | ADR 0009 and ADR 0010 are Proposed. Render stays the host. |
| 14 Engineering notes | Ongoing | `docs/ENGINEERING_EXPERIENCE.md` and `docs/PHASE_AUDIT.md`. |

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
- Describe a phase as complete because its first slice exists. The audit is `docs/PHASE_AUDIT.md`.
- Train a model. Phase 12 is `docs/ML_READINESS.md` only.

## Next smallest step

The fixture report, step counts, and mail-label correction are in commit `5311a87` on the free Render service and on Vercel. There was no new migration. Neon is still V1–V23. Do not edit V1–V23. Do not buy Render capacity. Do not connect a real mailbox. Do not set `VETTYOU_ROLE`. Set `VETTYOU_OPS_VIEWERS` on Render so the existing administrator can open `/capacity`. Do not put that address in git.
