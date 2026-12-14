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
| 5 Compatibility score | Partial | `compat-1` is a calculator. The package page shows the qualification match, resume coverage, and PDF readability as three separate cards. `compat-1` is still not on a page. |
| 6 Application dashboard | Partial | V21 snapshot and summary counts. One application per posting (409 on a second). No industry, category, or technology charts. |
| 7 Learning roadmap | Partial | V22 ranks gaps and stores a mark. A mark is not evidence. |
| 8 AI observability | Partial | V23 metadata and V25 posting and stage links. Cost per generation and per stage for operators, and per posting for the owner. No prompt text. |
| Application package | Built, deploy pending | `/jobs/{id}/package`: standard or AI-enhanced, three separate measures, Show evidence, rematch and new version, ZIP with SHA-256 list, own model-call cost. See the section below. |
| Job URL ingestion | Built, deploy pending | ADR 0011 and V24. Greenhouse, Lever, JobPosting JSON-LD. LinkedIn, Indeed, and Workday ask for a paste. |
| Browser extension | Proposed | ADR 0012. Not built. |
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

- Migration `V15__knowledge_entries.sql`. Do not edit it. Later migrations are V16 through V25. The next new one is V26.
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

## Application package

- Route `/jobs/{id}/package`. The jobs page opens it after Generate. It reads `GET /api/v1/jobs/{id}/package`, which makes no model call and changes nothing.
- Standard mode is the Java build that already existed. AI-enhanced starts a tailor run, writes and reviews drafts, and the person picks a draft to print. `POST /api/v1/tailor-runs/{runId}/drafts/{version}/resume` re-checks each bullet against the current saved lines, refuses a bullet that cites an unconfirmed line, renders with the same template, and saves a version with `origin = ai`. Coverage for an AI version uses the same scorer as a standard version.
- A run started while another is working returns that run. Cancel keeps finished work. Retry resumes from the last finished step. When the posting was read by the model, the tailor run reuses those requirements instead of paying for a second read.
- Show evidence: `GET /api/v1/jobs/{id}/resumes/{rid}/evidence` lists each printed bullet with its saved line, the source version that holds it, and its status. Unconfirmed matches are listed separately and are not printed. The source version is looked up when the page opens, not frozen with the resume.
- Rematch after an approved interview answer: the package flags changed evidence, Rematch re-checks the posting and builds a new version. The sent version, its frozen score, and its cover letter do not change. Approved interview answers raise the qualification match. A standard version prints only job and project lines, so an answer with no job heading appears on an AI-enhanced version, not on a standard one.
- ZIP: `Resume.pdf`, `Job.md`, `Job_Original.md`, `Compatibility_Report.pdf`, `Missing_Qualifications.md`, `Cover_Letter.md` when an approved letter was frozen with the application, and `SHA256SUMS.txt`.
- Cost: V25 links each model call to its posting, tailor run, and stage. Background reads and tailor runs pin the account and posting on the worker thread, so inline work in production now records rows. Before this, inline background calls on Render recorded no `ai_runs` row.
- The previously named Salesforce Forward Deployed Engineer posting was not available in the repository or the transcripts. Tests use synthetic nurse, welder, line cook, and financial analyst fixtures.

## Tests

- `ApplicationPackageIntegrationTest` (nurse and welder: three measures, ZIP entries and SHA-256 list, Show evidence, duplicate application 409, applied snapshot unchanged after an approved answer and a new version, cross-account 404 on every new route). `TailorRunIntegrationTest` (AI draft printed as `origin = ai`, evidence, start returns the working run, cancel, retry, unconfirmed line refused). `AiUsageIntegrationTest` (stage and posting link, per-generation view, other account 404). Full backend suite: 187 run, 0 failures, 1 skipped (live eval). Frontend: 66 passed.
- `ReviewIsolationTest`, `ResumeLinesTest`, `HybridRetrievalTest`, `ExactTokensTest`, and `HybridRankerTest` passed on `pgvector/pgvector:pg16`.
- `TechnologyNamesTest` passed.
- `KnowledgeIntegrationTest` passed on `pgvector/pgvector:pg16` (ownership, rejected stays rejected, text edit returns to candidate, Java versus JavaScript, delete removes the embedding). `EvidenceIndexTest` and `TailorWorkflowTest` passed in the same earlier run.
- `knowledge-page.spec.ts`: 1 passed.
- The Record page was opened at `http://127.0.0.1:4200/knowledge` against a temporary API on port 8080, not Neon. That stand-in should be stopped after the check. Starting the real API applies V15 to whatever database `SPRING_DATASOURCE_URL` points at.

## Do not

- Edit V1–V25. The next migration is V26.
- Add Pinecone, LangChain, Redis, Kafka, or a second language.
- Boot the API against Neon to try a migration. A boot applies every unapplied file. V24–V25 rollback is `backend/scripts/v24_v25_rollback.sql` (`docs/V24_V25_RECOVERY.md`). V21–V23 rollback is `docs/V21_V23_RECOVERY.md`. V19 rollback is `docs/V19_RECOVERY.md`.
- Build the browser extension before ADR 0012 is accepted and a legal read of the board terms is done.
- Buy a Render instance. The tuned image fit the free 512 MB cap, and the same cap is what the $7 plan provides. See `docs/RENDER_CAPACITY.md`.
- Apply `deploy/kubernetes/` or set `VETTYOU_ROLE` on Render before ADR 0009 or ADR 0010 is accepted.
- Create a paid cluster, or a `liminal-platform` repository, before the cost gates in ADR 0010 are true.
- Describe a phase as complete because its first slice exists. The audit is `docs/PHASE_AUDIT.md`.
- Train a model. Phase 12 is `docs/ML_READINESS.md` only.

## Next smallest step

Confirm the V24 and V25 production deploy recorded in `docs/PROGRESS.md`. Then try one AI-enhanced package on production with a synthetic account and read its cost on `/capacity` once the viewer variable is set. Do not buy Render capacity. Do not connect a real mailbox. Do not set `VETTYOU_ROLE`. Set `VETTYOU_OPS_VIEWERS` on Render so the existing administrator can open `/capacity`. Do not put that address in git.
