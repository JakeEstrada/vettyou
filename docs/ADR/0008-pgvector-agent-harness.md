# ADR 0008: pgvector retrieval inside the agent harness

- **Status:** Accepted
- **Date:** 2026-12-02

## Context

The tailor run already has a control layer: Java orders the four OpenAI roles, checks each response, and scores the result. That control layer is the agent harness. What it did not have was a vector store. A separate vector product would be a second database for a library that already lives in Postgres.

## Decision

- Keep the harness in the Java backend. It analyzes the posting, embeds the saved lines, asks pgvector for the nearest lines, then runs the matcher, writer, and reviewer. It does not add a Python or .NET agent framework.
- Store embeddings in the existing Postgres with the `vector` extension. Neon already allows that extension. Local Docker uses the `pgvector/pgvector:pg16` image, which is Postgres 16 plus the extension.
- Embed with OpenAI `text-embedding-3-small` (1536 dimensions) through the same server-side key. The embedding model is `AI_EMBEDDING_MODEL`.
- The harness shows those nearest lines and includes them in the matcher prompt. Nearness is not a match. The matcher still sees every saved line, and Java still drops a citation that is not on that line.
- One person's lines are re-embedded only when the text is not already stored for that account.

## Alternatives considered

- Pinecone, Qdrant, or Weaviate. A second database for a few dozen lines, with its own key and a sync job.
- LangChain or another agent framework. The backend is Java. A second runtime would own the prompt loop and could write past the checks.

## Consequences

- The next API start applies migration V14. On Neon that is `CREATE EXTENSION vector`. A local Postgres 16 volume from the old image cannot load the extension until the container is recreated from `pgvector/pgvector:pg16`.
- Tests that boot the API use that image too. They stub the embedding call. They do not call OpenAI.
