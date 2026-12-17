# How Vettyou uses a vector store, an AI harness, and Kubernetes

The running product is one Java process. It stores vectors in Postgres, and a Java harness orders the model calls. Kubernetes files exist for a later split. They are not applied, and production does not run on a cluster.

Today the site is three hosts: Vercel serves the Angular app, Render runs the Spring Boot API as one container, and Neon holds Postgres. The local API uses Postgres with the pgvector image on port 5434.

## Vector store

There is no separate vector database. Resume lines, knowledge lines, and their embeddings live in the same Postgres database as the rest of the account. Migration `V14__evidence_embeddings.sql` enables the `vector` extension and creates `evidence_embeddings`. Each row is one line for one account:

- `user_id` scopes the row. A search always filters on the signed-in account. Deleting the account deletes the rows.
- `line_key` is a hash of the line text. The same line is embedded once per account. A changed line is a new key. A line that is no longer in the record is deleted.
- `embedding` is `vector(1536)`, from OpenAI `text-embedding-3-small` (`AI_EMBEDDING_MODEL`). The model name and version are stored on the row (`V15`).
- An HNSW index uses cosine distance (`embedding <=> query`).

`EvidenceVectorStore` embeds only the lines that are missing, then asks Postgres for the three nearest lines to each job requirement. A neighbor farther than cosine distance 0.5 is dropped. That neighbor is a hint. It is not proof the person did the work, and it is not the match.

`V17__evidence_line_search.sql` adds an English `tsvector` on the same table. `HybridRetrieval` then fuses three lists for that account only:

1. Exact tokens in the requirement and the saved line.
2. Postgres word search on `line_tsv`.
3. The pgvector neighbors.

Reciprocal rank fusion (`vettyou.retrieval.rrf-k`, default 60) keeps up to five hits (`vettyou.retrieval.limit`). A hit still has to be one of the lines passed in for this call. Another account's embedding cannot come back.

Job postings, applications, and mail stay in ordinary tables. They are not embedded as evidence about the person.

## AI harness

The harness is Java in `com.vettyou.tailor`. It is not a Python agent framework, and the model never writes to the database. The model returns structured JSON. Java checks it, then Java saves it.

`AgentHarness` runs the first half of a tailor, in this order:

1. `JobParser` reads the posting into requirements, unless a checked reading was already saved.
2. `EvidenceRetriever` calls `HybridRetrieval` for this user's saved lines.
3. `ExperienceMatcher` sees every saved line plus those nearest hints, and labels each requirement supported, partial, or missing.

`TailorService.analyzeAndMatch` is the caller. It pins the model usage to that user, posting, and run, then stores the requirements, the matches, and the nearest hints on the tailor run.

`TailorWorkflow` runs the second half, after the match is saved:

1. `ResumeWriter` drafts bullets from the requirements, the matches, and the saved lines.
2. `RecruiterReviewer` checks that draft.
3. `FeedbackAnalyzer` turns findings into the next pass. `ScoringEngine` scores the saved record and the draft separately.
4. The loop stops when there is nothing left to fix, or after two revisions. A revision can ask the matcher to look again. It does not reread the posting.

A citation that is not on a saved line is dropped before anything is printed. The score shown to the person is a Vettyou estimate.

Limmy's chat is outside this harness. It is one short reply for the signed-in account. It does not save a resume and it does not write a tailor run. For coaching tips, Limmy also retrieves curated rows from `guidance_chunks` (ADR 0015): public hiring excerpts with optional embeddings, never mixed into a person's evidence table.

## Kubernetes

Production is still the single Render service with `VETTYOU_ROLE=all`. That one process serves HTTP and does the slow work inline. A restart can drop an in-memory job. Startup puts busy posting reads and tailor runs back on the queue.

The queue is the Postgres table `work_items` (`V18`), not Redis or Kafka. A worker claims a row with `FOR UPDATE SKIP LOCKED`. Handlers exist for `job-read`, `tailor-match`, `tailor-write`, and `tailor-review`. The kinds `embed`, `mail-sync`, `analytics`, and `eval` are reserved and have no handler yet.

`ProcessRole` is how the same image would split later:

| `VETTYOU_ROLE` | What it does |
| --- | --- |
| `all` | Today's Render process. HTTP and the slow work in one JVM. |
| `api` | HTTP only. Slow work is inserted into `work_items`. |
| `worker` | Claims the four kinds that have handlers. |
| `resume` | Claims tailor match, write, and review. |
| `documents` | Claims posting reads. |
| `embeddings`, `mail`, `analytics`, `eval` | Would claim only their reserved kind. Nothing handles those kinds yet. |

`deploy/kubernetes/` is a proposal (ADR 0009 and ADR 0010, both Proposed). Do not apply it. Do not point it at Neon or at www.vettyou.com.

- `namespace.yaml` is a Vettyou namespace: quota, limit range, service accounts, and a default network policy. That policy is untested.
- `api.yaml` is a deployment with `VETTYOU_ROLE=api`.
- `worker.yaml` is one background process for the four handled kinds.
- `workloads.yaml` splits resume and documents, and sets embeddings, mail, analytics, and eval to zero replicas.

The image those files name is `vettyou-api:proposed`. Secrets are not in the folder. Rollback, if a cluster were ever used, is the Render service with `VETTYOU_ROLE=all`.

A Render web service plus a Render background worker can split `api` and `worker` without a cluster. That split is also not turned on. ADR 0010 says a shared cluster for more than one product waits until the Render bill, and the queue, justify it.
