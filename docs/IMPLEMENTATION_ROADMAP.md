# Implementation roadmap

Each phase below says what already exists, what is missing, and what must not be broken. A phase is done only when its tests pass. Do not start the next phase on a failing one.

## Already decided

ADR 0001: one Java API, Angular, Postgres, Flyway. ADR 0006: IMAP to Private Email, confirm before a status change. ADR 0007: four model roles, Java checks, two revision passes, gaps stay gaps. ADR 0008: pgvector in the existing database, harness in Java, nearness is not proof.

Tenant isolation is permanent. Evidence, embeddings, applications, analytics, roadmaps, interviews, and prompts are loaded for the authenticated user only. New phases add a cross-account test with synthetic users from different professions. The product is not limited to software engineering. Personalization retrieves that user's approved record. It does not train a shared model on private text.

## Phase 1 — Professional knowledge base

**Exists.** Jobs and immutable write-ups, education, projects and README versions, claims with approve and reject, resume upload text, and the evidence index.

**Missing.** A home for certifications, cover-letter lines, pasted README excerpts that are not yet a project, and accomplishments that are not a job bullet. Embedding rows do not record the model or get deleted when the words change.

**First slice.** A `knowledge_entries` table and `/api/v1/knowledge` for those extra sources. New text starts as `candidate`. Only `approved` rows enter `EvidenceIndex`. Edit or delete removes the matching embedding hashes. Employment, projects, and schools stay in their own tables so the words are not copied twice.

**Shipped after that slice.** A project setting for professional, academic, or personal. Resume sentences that are not already saved become candidate lines. One review list includes README claims and knowledge entries for the signed-in account.

## Phase 2 — Hybrid retrieval

**Exists.** pgvector cosine search, top 3, drop distance above 0.5, owner filter. V17 adds an English `tsvector`. `HybridRetrieval` fuses exact tokens, that word search, and the vector hits for the signed-in account. `C++`, `C#`, `.NET`, `Java`, and `JavaScript` stay distinct. `vettyou.retrieval.rrf-k` and `vettyou.retrieval.limit` are configurable.

**Shipped in the retrieval slice.** The fused reason is stored on the hit. A filter can limit kind and setting inside the caller's lines. `backend/src/test/resources/retrieval/exact-cases.json` is the exact-channel set: precision 1, recall 5/6, because a paraphrase with no named tool is a miss for that channel. Docker does not satisfy Kubernetes. A near neighbor still does not prove a qualification.

**Conflict to avoid.** Replacing pgvector with another product.

## Phase 3 — Harness stages

**Exists.** Analyze, retrieve, match, write, review, rescore, two revisions, citation checks. The harness now calls `JobParser`, `EvidenceRetriever`, `ExperienceMatcher`, `ResumeWriter`, `RecruiterReviewer`, `FeedbackAnalyzer`, `ScoringEngine`, and `GapAnalyzer`. Fact checks still drop bad citations before those stages return. There is no interview stage yet.

**Conflict to avoid.** A new agent framework, or more than two revision passes.

## Phase 4 — Experience discovery interview

**Shipped.** `interview_questions` (V20). Opening `/api/v1/jobs/{id}/interview` asks about tailor gaps and about job-match rows that are partial or not shown. An answer is an `interview` knowledge row with status `candidate` and a setting of professional, academic, personal, or theoretical. Approval is the existing review action. Answering does not change the Vettyou estimate. Approving a theoretical row still leaves it out of the evidence index. A nurse and a welder cannot read each other's questions or answers.

## Phase 5 — Compatibility score

**Exists.** Two scores: `MatchScorer` (direct / transferable) and `TailorScore` (supported / partial / missing).

**Shipped as a calculator, not as the page number.** `CompatibilityScore` version `compat-1` renormalizes the weights in `vettyou.score` (required 50, preferred 15, responsibility 15). Direct or supported is 1. Transferable, partial, and academic are 0.5. Missing is 0. Unverified and eligibility are listed and left out of the average. A repeated requirement counts once. The tailor page still shows the existing coverage score. Neither number is an employer ATS score.

**Conflict to avoid.** Overwriting `MatchScorer` or `TailorScore` in place.

## Phase 6 — Application intelligence

**Shipped for the snapshot.** V21 stores the resume id, version, score, and cover letter the first time status becomes `applied`. `GET /api/v1/applications/summary` counts every status. Unanswered (`no_reply`) stays out of the rejection rate. The page says the counts do not show why an employer decided. A later resume does not replace the saved score.

**Not built.** Breakdowns by industry, category, and technology. Applications do not store those fields, so those charts are not implied by the counts.

## Phase 7 — Learning roadmap

**Shipped.** `GET /api/v1/learning` ranks required and preferred gaps on the signed-in account's postings. A gap is a requirement answered `gap`, or a judged requirement with no direct or transferable support. `PUT /api/v1/learning` saves interested, learning, practicing, or completed (V22). That mark is not a knowledge entry and does not change a score. Another account's gaps are not listed.

## Phase 8 — AI observability

**Partial.** `ai_runs` (V23) records one row per provider call: provider, model, prompt version, kind, token counts, a versioned price estimate, duration, retries, validation failures, and an error code. The price table is `openai-standard-2026-12-14`. No prompt or answer is stored. `GET /api/v1/ops/ai` returns SQL totals and a group by prompt version. That version is the step. Other accounts get 404. There is still no child step table and no link from a row to a work item.

## Phase 9 — Evaluation

**Partial.** `FixtureEvalTest` runs the confusion cases through the Java checkers and reports precision, recall, citation accuracy, and the unsupported-claim catch rate. Exact-channel precision is 1 and recall is 5/6. Kept citations match the line. A direct claim with no real quote, including a posting that says to ignore the instructions, is refused. A rejected line is absent. An academic project is labeled academic, and `compat-1` scores academic at 0.5. `VETTYOU_EVAL_LIVE=true` only enables a test that does not call a provider. A live model score is not built.

## Phase 10 — Background processing

**Partial.** `work_items` (V18) claims with `FOR UPDATE SKIP LOCKED`, an idempotency key, attempt limit, backoff, and a dead state. V19 records start and finish times. `VETTYOU_ROLE=all` still runs jobs inside the API process, which is production today. `api` enqueues. `worker` claims only `job-read`, `tailor-match`, `tailor-write`, and `tailor-review`. Embed, mail-sync, analytics, and eval kinds are reserved and have no handler; a claim of one fails the row instead of running an empty worker. A Postgres permit caps OpenAI calls. The capacity page shows queue depth for configured viewers. No Redis, RabbitMQ, Kafka, or dead-letter table.

## Phase 11 — Email

**Exists.** ADR 0006 and V11–V12. IMAP, encrypted password, folder rules, confirm before status, no send or delete.

**Partial.** UID and UIDVALIDITY cursors exist, and a rerun skips a UID already stored. Categories now include assessment and scheduling, with confidence `high`, `none`, or `corrected`. `PUT /api/v1/mail/messages/{id}/category` corrects a pending label and does not change an application. Assessment and scheduling do not become a status. Offers were already a category. The default host stays `mail.privateemail.com`. Still missing: HTML sanitizing, `In-Reply-To` and `References`, sync past 200 messages, and any connection to a real mailbox. Do not connect one until that person supplies a password out of band. Do not put that password in the repo, a prompt, or a log.

## Phase 12 — Machine learning readiness

**Documented.** `docs/ML_READINESS.md` names the columns a later model could use, the ban on target leakage, and the rule that unanswered applications are not negative labels. No model is trained. No Python service.

## Phase 13 — Production hosting, including Kubernetes

**Do not change production until ADR 0009 or ADR 0010 is Accepted.** Neither is accepted. The API and the background roles are one image (`VETTYOU_ROLE`). Render can run a web service plus a worker. A shared managed cluster for Vettyou, Finantrac, and Paarth is a real option after the cost gates in ADR 0010, not a local exercise and not the next deploy. The comparison is `docs/SHARED_CLUSTER.md`. Unapplied manifests are in `deploy/kubernetes/`. Vercel and Neon stay. Cluster Terraform, if it is ever written, goes in a separate repository.

## Phase 14 — Engineering notes

`ENGINEERING_EXPERIENCE.md` and `SYSTEM_DESIGN.md` start that set. Extend them when a phase lands, and say whether the behavior is shipped, partial, or only a recommendation.

## Suggested order

1. Finish Phase 1 until approved extra evidence is cited and stale embeddings are gone.
2. Phase 2 retrieval, because Phase 3 and Phase 4 should call it.
3. Phase 3 names and fact check, then Phase 4 interview, then Phase 5 score.
4. Phase 10 queue before leaning on more slow jobs.
5. Phase 6 and Phase 7 read the score and the gaps.
6. Phase 8 and Phase 9 alongside the harness, not after a rewrite.
7. Phase 11 on the mail that already exists.
8. Phase 12 as a document. Phase 13 only with an ADR. Phase 14 continuously.
