# System design

This is the target shape. Shipped behavior is marked. Everything else is the design to implement, not a claim that it is already running.

## Shape

```mermaid
flowchart TB
  subgraph client [Angular]
    Record[Record and review]
    Tailor[Tailor a posting]
    Track[Applications]
    Learn[Learning roadmap]
  end
  subgraph api [Spring Boot monolith]
    Auth[Session and ownership]
    KB[Knowledge base]
    Harness[Agent harness]
    Score[Score calculator]
    Queue[work_items worker]
    Mailbox[IMAP adapter]
  end
  subgraph data [Postgres]
    Rows[Jobs projects schools claims applications]
    Vectors[pgvector embeddings]
    QueueRows[work_items]
  end
  client --> Auth
  Auth --> KB
  Auth --> Harness
  Harness --> KB
  Harness --> Vectors
  Harness --> Score
  Queue --> Harness
  Mailbox --> Track
  KB --> Rows
  KB --> Vectors
```

One process owns checks and writes. The model is called only from `OpenAiClient`.

## Knowledge base

Source rows stay where they are when they already have a table.

| Source | Table | How it becomes evidence |
| --- | --- | --- |
| Employment | `work_experiences`, `source_versions` | Lines the person wrote. Kept. |
| Project README | `projects`, `project_source_versions`, `evidence_claims` | Candidate until approved. Rejected stays off the resume. |
| Education | `educations` | One line per school. |
| Certification, skill note, prior resume line, cover letter, documentation, pasted README, accomplishment | `knowledge_entries` | Candidate until approved. |

```mermaid
erDiagram
  users ||--o{ knowledge_entries : owns
  users ||--o{ evidence_embeddings : owns
  knowledge_entries {
    uuid id
    uuid user_id
    text source_type
    text original_text
    text normalized_text
    text technologies
    text status
    text content_hash
  }
  evidence_embeddings {
    uuid user_id
    text line_key
    uuid source_id
    text embedding_model
    text embedding_version
    vector embedding
  }
```

An edit that changes normalized text returns the row to `candidate` and deletes embeddings for the old hashes. A delete does the same. A rejected row cannot be approved until the text itself changes. The extractor is not given a path that flips `rejected` back to `approved`.

## Retrieval

Shipped path: embed the requirement, cosine distance, drop above 0.5, keep three.

Target path, Phase 2:

```mermaid
sequenceDiagram
  participant Harness
  participant SQL
  participant Vector as pgvector
  Harness->>SQL: full text and exact tokens, this user, approved lines
  Harness->>Vector: cosine neighbors, same filters
  Harness->>Harness: reciprocal rank fusion
  Harness->>Harness: attach why this row was kept
```

Fusion score for a document is the sum over channels of `1 / (k + rank)`. `k` and the channel weights are configuration. Exact token match is its own channel so JavaScript cannot satisfy Java.

Semantic rank never sets support to direct by itself.

## Harness

```mermaid
sequenceDiagram
  participant API
  participant Java
  participant Model
  API->>Java: start run
  Java->>Model: parse posting
  Java->>Java: drop quotes that are not in the posting
  Java->>Java: hybrid retrieve approved lines
  Java->>Model: match
  Java->>Java: drop bad citations
  Java->>Model: write from accepted lines
  Java->>Java: fact check
  Java->>Model: review
  Java->>Java: score
  Java->>Java: at most two revisions
```

Interview questions, when built, write candidates. They do not call the writer.

## Score

A later formula, stored with a version string:

`score = sum(weight_c * coverage_c) / sum(weight_c for categories that apply)`

Coverage is the mean of requirement credits in that category. Credits are defined in the Phase 5 note in the roadmap. Eligibility failures are listed beside the score and are not averaged in. Duplicate evidence for the same requirement does not add a second credit.

The number is a Vettyou compatibility estimate.

## Queue

```mermaid
stateDiagram-v2
  [*] --> queued
  queued --> running: claim
  running --> done: success
  running --> queued: retry
  running --> dead: attempts exhausted
  queued --> cancelled: cancel
  running --> queued: lease expired
```

Claim returns an expired running row to `queued`, or to `dead` when the attempt budget is already spent, then locks one queued row. A role can limit that lock to its own kinds. The same idempotency key does not insert a second row.

## Mail

The adapter returns messages. Java classifies. The person confirms a link to an application. The stored secret stays encrypted. Revoking the connection deletes stored messages for that account and leaves application rows in place.

## Hosting the API and the worker

ADR 0009 and ADR 0010 are Proposed. Production stays on Render with `VETTYOU_ROLE=all`. The same image can run as `api`, `worker`, `resume`, or `documents`. Embeddings, mail, analytics, and evaluation roles exist so a later container can claim those kinds. Nothing enqueues them yet. Manifests under `deploy/kubernetes/` describe a Vettyou namespace on a shared cluster and are not applied. The cost comparison is `docs/SHARED_CLUSTER.md`. The tuned image peaked at 278 MB inside a 512 MB cap during boot, registration, and a PDF (`docs/RENDER_CAPACITY.md`). Production stays on the free Render service.

## Interview diagrams to redraw

The four diagrams above are the ones to walk through: the deploy path, the evidence lifecycle, a tailor sequence, and the queue states. Say which boxes are running today and which are still design.
