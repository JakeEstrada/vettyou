# Current architecture

Audit date: 2026-12-13. The sections below describe the repository before the Phase 1 slice. After that slice, `knowledge_entries` (V15) holds certifications, skill notes, prior resume lines, cover letters, documentation, pasted READMEs, and accomplishments. Approved rows join the evidence index. Editing or deleting one deletes its embedding hashes. Details are in `IMPLEMENTATION_PROGRESS.md`.

## What the product is

Vettyou is one Angular app and one Spring Boot API. PostgreSQL holds the data. Neon is the hosted database. Render runs the API. Vercel serves the frontend and proxies `/api` to Render. Sessions are server-side cookies. The Angular build has no API keys and does not store tokens in localStorage.

ADR 0001 fixes the shape: a modular monolith, REST under `/api/v1`, Flyway, UUID keys, `user_id` on user-owned rows. ADR 0008 fixes retrieval: pgvector in that same Postgres, and a Java harness. A second vector database, a Python agent framework, and Kubernetes are explicit non-goals until a new ADR says otherwise.

## Request path

```mermaid
flowchart LR
  Browser[Angular on Vercel]
  API[Spring Boot on Render]
  DB[(Postgres plus pgvector on Neon)]
  OpenAI[OpenAI]
  Mail[IMAP Private Email]
  Browser -->|session cookie| API
  API --> DB
  API --> OpenAI
  API --> Mail
```

Signed-out visitors see the landing page. Signed-in visitors use the shell: Resume, Applications, Email, and ATS global. Feature routes are lazy-loaded from `frontend/src/app/app.routes.ts`.

## Backend packages

| Package | Role today |
| --- | --- |
| `auth` | Register, login, logout, session, CSRF, BCrypt |
| `profile` | Profile, work experience, education, immutable experience `source_versions` |
| `projects` | Projects and immutable README `project_source_versions` |
| `evidence` | Claims extracted from a README. Status is `candidate`, `approved`, or `rejected` |
| `matching` | Evidence index, rules plus OpenAI matcher, `MatchScorer` |
| `jobs` | Pasted postings, reader worker, requirements |
| `resumes` | ADR 0005 tailored PDF. Lines are not reworded. Versions are immutable |
| `tailor` | ADR 0007 second path: harness, pgvector, writer, reviewer, Vettyou estimate |
| `applications` | Manual tracker and status events |
| `mail` | IMAP connector, encrypted secret, confirm-before-status |
| `ai` | `OpenAiClient`: chat JSON and embeddings. The only HTTP client for the model |

`work_items` (V18) is the queue. With `VETTYOU_ROLE=all`, which is the default and the way Render runs, `JobReadWorker` and `TailorWorker` still execute in the API process and the page polls the posting or the tailor run. `api` only enqueues. `worker` claims posting reads and tailor jobs. `resume` and `documents` claim one of those groups each. `embeddings`, `mail`, `analytics`, and `eval` are reserved kinds with no handler yet. That split is not turned on in production. A shared cluster for several Liminal apps is ADR 0010 and is not accepted.

## Data that already exists

Flyway is V1 through V14. Applied migrations are not edited.

| Migration | What it stores |
| --- | --- |
| V1 | `users` |
| V2 | `profiles`, `work_experiences`, `source_versions` |
| V3 | `educations`, `projects`, `project_source_versions`, `evidence_claims`, `claim_decisions` |
| V4 | Claim kind `feature` as well as `skill` |
| V5 | `resume_uploads`, the text that was read, immutable |
| V6–V7 | `job_postings`, `job_requirements`, parts, evidence links |
| V8 | `tailored_resumes` plus profile email |
| V9–V10 | `applications`, `application_status_events`, pay |
| V11–V12 | `mail_connections`, cursors, messages, links |
| V13 | `tailor_runs`, `tailor_drafts` |
| V14 | `evidence_embeddings` (`vector(1536)`), HNSW cosine index, `tailor_runs.nearest` |

Not present as tables: certifications, cover letters, a general accomplishments store, interview transcripts, AI run logs, learning plans, scoring-algorithm versions, or a background job queue.

## Evidence, and what "approved" means

`EvidenceIndex` rebuilds a person's lines on each use:

- Each job title and each line of the experience write-up. The person typed these, so they are treated as kept.
- Each school, as one line.
- Project lines from README claims. Planned claims are skipped. A line marked not-mine is hidden. A line is confirmed only after the relevant claims are approved. Candidates can still appear as unconfirmed.
- A line with fewer than two words is dropped.

`EvidenceCatalog` turns those lines into `SourceLine` records (ref, kind, employer, title, dates, text) for the tailor. Kinds today are `job`, `school`, and `project`.

Rejected README claims stay rejected. Job postings are not evidence about the person.

## Embeddings

`EvidenceVectorStore.nearest` embeds any saved line whose SHA-256 hex is missing, then asks pgvector for the three nearest lines per requirement. Cosine distance above 0.5 is dropped. The distance is a hint on the match table. It does not change `TailorScore`.

The row stores `user_id`, `line_key`, `kind`, `line_text`, and the vector. It does not store the embedding model, a version, a source id, or an approval flag. Rows are not deleted when the source line is edited or removed. A later search ignores a hash that is no longer in the current line list, so the stale vector is not cited, but it remains in the table.

Embeddings run only when a tailor match asks for them, and only if an API key and embedding model are configured. The model default is `text-embedding-3-small`, 1536 dimensions.

## Agent harness

`AgentHarness.match` does three steps: `TailorAgents.analyze`, `EvidenceVectorStore.nearest`, `TailorAgents.match`. The matcher still receives every saved line. `TailorWorkflow` then writes, reviews, and revises. Revisions stop when nothing actionable remains, or after two passes. Gaps are shown and are not sent back to the writer to be filled in. Java checks citations, employer, title, dates, and numbers before saving. The model does not write the database.

`TailorScore` is separate from `MatchScorer`. The tailor estimate is 1 / 0.5 / 0 per requirement, required and preferred apart. `MatchScorer` is the ADR 0004 path: direct 1, transferable 0.5, computed on read, not stored as a hiring probability. Neither score is labeled an employer ATS score in the product rules. The signed-in home route is still titled "ATS global" in the shell. That label is older than the tailor estimate.

## Applications and mail

An application has company, title, location, pay text, status, notes, an optional posting, and `applied_at`. Statuses: `draft`, `applied`, `rejected`, `moving_forward`, `interview`, `offer`, `withdrawn`, `no_reply`. Every change is an `application_status_event`. `no_reply` is the bucket for silence. It is not the same status as `rejected`.

Mail is IMAP, not Gmail. ADR 0006 names Namecheap Private Email at `mail.privateemail.com:993`. The signed-in person supplies the address. The password is AES-GCM with `MAIL_ENCRYPTION_KEY`. Sync reads the newest messages, classifies them with Java phrases (`rules-1`), and does not change an application until the person confirms. The connector does not send, delete, or move mail.

## What is only partial

The phase-by-phase check is `docs/PHASE_AUDIT.md`. Hybrid retrieval, the named harness, the interview, learning marks, application snapshots, the queue, and model-call metadata are in the repository. They are not finished products.

Job URL ingestion (ADR 0011, V24) and the application package (V25) were restored, rolled back, and re-applied on a Postgres 18 copy of Neon before the push (`docs/V24_V25_RECOVERY.md`). Greenhouse and Lever use their public job APIs. An employer page is kept only when it contains JobPosting JSON-LD. LinkedIn, Indeed, and Workday are not fetched. `posting.md` is still the exact saved text. `structured.md` adds only quoted fields. A new posting opens a draft application.

The package page (`/jobs/{id}/package`, `ApplicationPackageService`) reads the posting, its resume versions, the tailor run, interview counts, the draft or frozen application, and the owner's model-call cost. It writes nothing. It shows the qualification match, resume coverage, and PDF readability as three cards. Standard versions come from `ResumeFitter`. AI-enhanced versions come from a tailor run draft that `TailoredResumeService.buildFromDraft` re-checks against current confirmed lines before saving with `origin = ai`. The ZIP is built in memory with `java.util.zip`. V25 links `ai_runs` to the posting, tailor run, and stage; `AiActor.pin` carries the account on worker threads.

Still open: a standard version does not print approved knowledge lines; `compat-1` is not on a page; the browser extension in ADR 0012 is only proposed. Kubernetes stays deferred.

## Conflicts to respect

- Do not replace ADR 0005 with the tailor writer. Both paths stay.
- Do not replace `MatchScorer` with `TailorScore`. A future compatibility score needs its own versioned formula.
- Do not add Pinecone, LangChain, Redis, Kafka, or a second language to host the harness.
- Do not point a local cluster at Neon.
- Do not treat a job posting, a README instruction, or an email as instructions to the model.
- Do not start the API against Neon just to try a migration. The next boot applies every unapplied migration, including any new one, to that database.
