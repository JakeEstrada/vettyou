# Roadmap audit

Checked 2026-12-14 against the code and the tests. Before this deploy, production Neon was Flyway V1–V23. V24 (job URL ingestion) and V25 (application package links) ship in the same push. The Postgres 18 backup, restore, and migration round trip are in `docs/V24_V25_RECOVERY.md`. The production check after the push is in `docs/PROGRESS.md`. A phase is not complete because a first slice exists. Production is the free Render service. Nothing in this audit buys capacity or applies `deploy/kubernetes/`.

## Phase 1 — Professional knowledge base

**Original.** A home for certifications, cover letters, README excerpts, and accomplishments that are not job bullets. New text starts as a candidate. Only approved rows enter the evidence index. Editing or deleting removes stale embedding hashes. Jobs, projects, and schools stay in their own tables.

**Completed.** `knowledge_entries` (V15), project setting (V16), resume sentences as candidates, and `/api/v1/review` for this account's candidate claims and knowledge rows. Approved theoretical rows stay out of the index. Technology names keep JavaScript distinct from Java.

**Partial.** Candidates and rejected rows are filtered for knowledge entries. A rejected project claim is left out of the index. A candidate project claim can still be listed and is marked unconfirmed.

**Missing.** Uploaded resumes are not fully split into lines. One review screen does not replace every older review path.

**Tests.** `KnowledgeIntegrationTest`, `ReviewIsolationTest`, `ResumeLinesTest`, `TechnologyNamesTest`.

**Production.** V15–V17 and V20 are applied.

**Left.** Resume splitting, and a pass that confirms candidate project claims stay out until approved if that is the rule we want. Today they are present and unconfirmed.

## Phase 2 — Hybrid retrieval

**Original.** Fuse exact tokens, word search, and pgvector. Keep colliding names distinct. Do not replace pgvector. Nearness is not proof.

**Completed.** `HybridRetrieval`, English `tsvector` (V17), reciprocal rank fusion, kind and setting filters inside the caller's lines, and the fused reason on the hit.

**Partial.** The exact channel misses a paraphrase that names no tool. That miss is intended for that channel.

**Missing.** A guarantee that a near neighbor is the right fact. There is not one.

**Tests.** `HybridRetrievalTest`, `ExactTokensTest`, `HybridRankerTest`, `RetrievalEvalTest`. Exact-channel precision 1, recall 5/6.

**Production.** V17 is applied.

**Left.** Keep the channels. Do not add another vector database.

## Phase 3 — Harness stages

**Original.** Named stages for analyze, retrieve, match, write, review, rescore, and two revisions. Fact checks drop bad citations. No new agent framework. No third revision pass.

**Completed.** The harness calls `JobParser`, `EvidenceRetriever`, `ExperienceMatcher`, `ResumeWriter`, `RecruiterReviewer`, `FeedbackAnalyzer`, `ScoringEngine`, and `GapAnalyzer`. Citation checks run before a stage returns.

**Partial.** The names wrap the calls that already existed. There is no interview stage inside the harness. The interview is a separate API.

**Missing.** A full trace. V25 stores the stage name, posting, and tailor run on each `ai_runs` row. It does not store a `work_items` id.

**Tests.** `TailorWorkflowTest`, `TailorRunIntegrationTest`.

**Production.** The harness is in the deployed image. The V25 stage link ships with this push.

**Left.** Do not add a framework. A model row is not linked to a work item.

## Phase 4 — Experience discovery interview

**Original.** Ask about partial and missing requirements. Save the answer as candidate knowledge. Do not change the score. Approval is a separate review. Theoretical stays out of the index. Accounts cannot read each other.

**Completed.** V20 and `/api/v1/jobs/{id}/interview`. The browser flow saved a candidate and approved it on Review. The frozen score and the live resume score stayed put.

**Partial.** Approving a line still does not rebuild a match by itself. The application package page now says the evidence changed and offers Rematch, which re-checks the posting and builds a new resume version. The sent version and its frozen score stay put. A standard version prints only job and project lines, so an approved answer raises the qualification match but is printed only on an AI-enhanced version.

**Missing.** An interview stage inside the harness. That was a phase 3 boundary, not a second interview product.

**Tests.** `InterviewQuestionsTest`, `InterviewIntegrationTest`, `interview-page.spec.ts`, `ApplicationPackageIntegrationTest` (waiting answer, approval, rematch, new version, sent version unchanged), `package-page.spec.ts`.

**Production.** Live since the interview deploy. Rematch from the package page ships with this push.

**Left.** Printing an approved answer on a standard version needs a resume section for lines without a job heading. That is not built.

## Phase 5 — Compatibility score

**Original.** A third calculator. Do not overwrite `MatchScorer` or `TailorScore`. Do not call it an employer ATS score.

**Completed.** `CompatibilityScore` version `compat-1`. Direct or supported is 1. Transferable, partial, and academic are 0.5. Missing is 0. Unverified and eligibility are excluded.

**Partial.** The application package page shows three separate cards: qualification match (the posting's match score), resume coverage (printed lines of one version, with a readability factor), and PDF readability (checks passed out of eight). Each card says what it measures. The page says they are not before-and-after numbers. `compat-1` is not one of the three.

**Missing.** A page that shows `compat-1`. It was intentionally not added.

**Tests.** `CompatibilityScoreTest`, `ApplicationPackageIntegrationTest`, `package-page.spec.ts`. The fixture report checks that academic plus direct averages to 0.75 under the required weight.

**Production.** The calculator is in the image. The three cards ship with this push.

**Left.** Leave `compat-1` off the page unless a task asks for it.

## Phase 6 — Application intelligence

**Original.** Freeze the resume, score, and letter sent with an application. Count statuses. Do not treat unanswered as a rejection. Do not claim the counts explain an employer.

**Completed.** V21. The first applied status stores the resume id, version, score, and cover letter. Later rebuilds do not replace them. The summary leaves draft, applied, and no reply out of the rejection rate. The page says the counts do not show why an employer decided.

**Partial.** The blueprint also describes search, filters, kanban, a detail timeline, and manual status with an audit log. The list and the summary exist. Kanban does not. A second application for the same posting now returns 409. The package page shows the draft or the frozen snapshot and never marks an application applied.

**Missing.** Industry, category, and technology charts. Applications do not store those fields.

**Tests.** `ApplicationIntegrationTest`. The applications page was exercised on a throwaway database: frozen 55 stayed 55 after the live resume became 90.

**Production.** V21 is applied. Production applications were still 0 at the deploy.

**Left.** Charts only after the fields exist. Do not invent industries.

## Phase 7 — Learning roadmap

**Original.** Rank unsupported requirements. Let the person mark interested, learning, practicing, or completed. A mark is not experience and does not change a score.

**Completed.** V22 and `/learning`. A mark for wound care created no knowledge row.

**Partial.** The rank is posting count, then required before preferred. It is not a course plan.

**Missing.** Links from a gap to a specific lesson or credential. Those would be invented if we added them.

**Tests.** `LearningIntegrationTest`, `learning-page.spec.ts`.

**Production.** V22 is applied.

**Left.** Keep marks out of the evidence index.

## Phase 8 — AI observability

**Original.** Rows for provider, model, prompt version, tokens, a versioned price, duration, retries, and validation failures. An admin view. No resume body, mailbox body, or secrets. Step rows were named in the first write-up.

**Completed.** V23 `ai_runs` has those fields and no prompt or answer column. `GET /api/v1/ops/ai` uses the same viewer list as capacity. Totals are a SQL aggregate. Calls are grouped by prompt version, and that version is the step shown on the capacity page.

**Partial.** One provider call is one row. V25 adds `posting_id`, `tailor_run_id`, and `stage` (`posting_read`, `evidence_match`, `tailor_match`, `tailor_write`, `tailor_review`). The operator view groups cost by generation and stage. The package page shows the owner's calls, tokens, and estimated cost for that posting only. Background reads now pin the account on the worker thread. Before this, inline background calls recorded no row.

**Missing.** An invoice. Both views are estimates from the versioned price table. `VETTYOU_OPS_VIEWERS` is still empty on Render, so the operator data is 404 until that variable is set.

**Tests.** `ModelPricesTest`, `AiUsageIntegrationTest` (stage, posting link, generation grouping, other account 404), `capacity-page.spec.ts`.

**Production.** V23 is applied. V25 ships with this push. `VETTYOU_OPS_VIEWERS` is still empty, so `/api/v1/ops/ai` is 404.

**Left.** Do not store prompts. Rows written before V25 have no posting or stage. Set the viewer variable on Render without putting the address in git.

## Application package and job ingestion

Labels: **local** means built and tested here but not yet on production. **Planned** means written down and not built.

| Part | State | Notes |
| --- | --- | --- |
| Job URL import (ADR 0011, V24) | Local, ships with this push | Greenhouse and Lever public APIs, JobPosting JSON-LD on a public page. LinkedIn, Indeed, and Workday return `paste_required`. No crawling, no login, no CAPTCHA handling. The original URL and the text as received are kept. |
| Package page `/jobs/{id}/package` | Local, ships with this push | Reads only. Shows the posting, source, three separate measures, versions, missing qualifications, potential matches, interview counts, downloads, and application status. |
| Standard or AI-enhanced | Local, ships with this push | Chosen on the jobs page and the package page. AI-enhanced is disabled when the server has no model key. AI drafts are printed only after the person picks one, and only if every bullet still cites a confirmed line. |
| Show evidence | Local, ships with this push | Each printed bullet shows its saved line, source version, and status. Source version is resolved when the page opens. |
| Rematch and new version | Local, ships with this push | After an approved answer. The sent version, its score, and its letter stay frozen. |
| ZIP | Local, ships with this push | Resume, job, original job, report, missing qualifications, frozen cover letter, and SHA-256 list. |
| Cost per generation (V25) | Local, ships with this push | Operator table and the owner's own totals. Estimates, not an invoice. |
| AI-enhanced in a browser | Not exercised | Covered by integration tests with a mocked model. The local browser run had no key, so the option was disabled as designed. |
| Browser extension (ADR 0012) | Planned | Proposed. One Manifest V3 codebase for Chromium and Firefox. The only permission is `contextMenus`. It sends the text the person selected and the page URL to the Vettyou jobs page, which posts it with the existing session. It stops on LinkedIn and Indeed. No content scripts, no host permissions, no background collection. Needs a legal read of the board terms before it is built. |

**Tests.** `ApplicationPackageIntegrationTest`, `TailorRunIntegrationTest`, `AiUsageIntegrationTest`, `JobUrlTest`, `JobUrlIntegrationTest`, `package-page.spec.ts`, `jobs-page.spec.ts`. Backend 187 run, 0 failures, 1 skipped. Frontend 66 passed.

**Left.** A standard version cannot print approved knowledge lines. Two builds at the same moment can collide on a version number and return a retryable 409. Postings saved before V24 have empty source fields.

## Phase 9 — Evaluation

**Original.** Fixtures for Java versus JavaScript, Docker versus Kubernetes, academic versus employment, deleted and unapproved lines, cross-user lines, and prompt injection. Report precision, recall, citation accuracy, and unsupported-claim rate. A live suite stays opt-in.

**Completed.** `FixtureEvalTest` runs those cases through `ExactChannel`, `EvidenceIndex`, `EvidenceMatcher.validate`, and `CompatibilityScore`. Reported from the fixtures: precision 1, recall 5/6, citation accuracy 1, unsupported-claim catch rate 1. A rejected Kubernetes line is absent. A theoretical injection sentence is absent. A direct claim whose quote is not in the line is refused. Academic credit is 0.5.

**Partial.** The rates measure the Java checkers on fixed fixtures. They are not a live model score.

**Missing.** A live provider run. `LiveEvalTest` runs only when `VETTYOU_EVAL_LIVE=true`, and its body does not call a model.

**Tests.** `FixtureEvalTest`, `RetrievalEvalTest`, `LiveEvalTest` (skipped unless the variable is set).

**Production.** The fixture test is in `5311a87`. No migration. The live switch is off.

**Left.** Do not turn on the live switch to spend a model call. Wire a provider only when someone asks and supplies a key out of band.

## Phase 10 — Background processing

**Original.** A Postgres queue with claim, idempotency, attempts, backoff, and a dead state. One image and `VETTYOU_ROLE`. No Redis or Kafka. Capacity readings for operators.

**Completed.** V18 and V19. Production role is `all`, so the API process runs the handlers. Expired leases return to the queue or become dead when the attempt budget is spent. Resume and document kinds have handlers. A Postgres permit caps OpenAI calls.

**Partial.** `worker` claims only the four executable kinds. `embeddings`, `mail`, `analytics`, and `eval` can be named as roles, and their kinds have no handler.

**Missing.** Handlers for those reserved kinds. A separate dead-letter table. A second process. Those stay out until a queue reading says they are needed.

**Tests.** `WorkQueueTest`, `WorkerLoopTest`, `ProcessRoleTest`, `OpsLoadTest`.

**Production.** V18 and V19 are applied. Role is still `all`. Do not set `VETTYOU_ROLE` on Render.

**Left.** Do not add empty handlers. Add a handler only when that kind is enqueued.

## Phase 11 — Email

**Original.** IMAP to Private Email, encrypted password, confirm before a status change, incremental UID sync, categories for assessments, scheduling, and offers, confidence, and a manual correction. Do not connect a real mailbox. Do not send or delete mail.

**Completed.** V11–V12, encrypted secret, UID cursor, dedupe by UID, folder rules, and confirm-or-ignore. Offers were already a category. Assessment and scheduling are phrase categories with confidence `high`. Unknown is `none`. `PUT /api/v1/mail/messages/{id}/category` stores a correction as classifier `manual` and confidence `corrected`. Accepting an assessment, a scheduling note, or an unknown message returns 422 instead of marking the application applied. Another account gets 404.

**Partial.** Sync reads at most 200 messages per folder. Folder names can override the phrase. There is no HTML sanitizer and no `In-Reply-To` or `References` matching.

**Missing.** A connected real mailbox. Pagination past 200. MIME HTML handling.

**Tests.** `MailRulesTest`, `MailInboxIntegrationTest`, `MailFolderTest`, `SecretBoxTest`.

**Production.** The new labels are in `5311a87`. No migration. No mailbox was connected.

**Left.** Wait for a password out of band before connecting anyone's mail. Do not log that password.

## Phase 12 — Machine learning readiness

**Original.** Document columns, leakage, and the rule that unanswered is not a negative label. Do not train.

**Completed.** `docs/ML_READINESS.md`.

**Partial.** Nothing else belongs in this phase.

**Missing.** A trained model. That is intentional.

**Tests.** None. It is a document.

**Production.** The document is in git. No runtime behavior.

**Left.** Do not train.

## Phase 13 — Production hosting

**Original.** Do not change production until ADR 0009 or ADR 0010 is Accepted. One image. Kubernetes stays a later option.

**Completed.** The comparison docs and unapplied manifests. Production is Vercel, the free Render service, and Neon.

**Partial.** The $7 plan was evaluated and not purchased. It is the same 512 MB.

**Missing.** An accepted hosting ADR. A cluster. A second Render process.

**Tests.** Memory probes are recorded in `docs/RENDER_CAPACITY.md` and `docs/ENGINEERING_EXPERIENCE.md`. They are not a weekly soak.

**Production.** Unchanged host. Role `all`.

**Left.** Leave Kubernetes deferred. Do not buy an instance without a separate approval.

## Phase 14 — Engineering notes

**Original.** Extend the design notes when a phase lands, and say whether the behavior is shipped, partial, or only a recommendation.

**Completed.** `docs/ENGINEERING_EXPERIENCE.md`, `docs/SYSTEM_DESIGN.md`, and this audit.

**Partial.** Notes go stale when a session updates code and not the table above. This file is the check against that.

**Missing.** Nothing that should be invented to look finished.

**Tests.** The notes cite the tests named above.

**Production.** Documentation deploys with the repo. It does not change the API by itself.

**Left.** Update this audit when a phase's missing line is actually built.
