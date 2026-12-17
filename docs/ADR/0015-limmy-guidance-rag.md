# ADR 0015: Limmy public-guidance RAG

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

A YouTube transcript corpus (`Vettyou_transcript_corpus.json`) holds recruiter and hiring advice. Limmy should use the best of that advice when answering job-search questions. Blueprint section 10A says recommendations come from public or curated guidance, not other users' private text, and no shared model is trained on private user data.

## Decision

Use **retrieval-augmented generation (RAG)** over a curated guidance library, not fine-tuning:

1. An offline script picks short, high-signal excerpts from the corpus into a seed file under `backend/src/main/resources/guidance/`.
2. Postgres table `guidance_chunks` stores those excerpts with source title, channel, URL, topic, quote text, a `tsvector`, and an optional `vector(1536)` embedding. Rows are **not** scoped by `user_id`. They are product guidance, never evidence about a person.
3. On Limmy chat, Java embeds (or keyword-searches) the person's latest message, retrieves a few chunks, and appends them to the prompt as **Published guidance**. The account record stays separate.
4. System rules: guidance is not the person's experience; never invent skills or metrics from guidance; adapt to every profession even when sources lean technical; keep replies short enough to speak.
5. Corpus `reusePermission` is currently `Not verified`. Seed excerpts stay inside the product for coaching. Do not republish full transcripts. Expand the seed only after a human review of sources.

Eval tests stub embeddings or use keyword retrieval so CI does not spend OpenAI calls. They check that advice questions load guidance into the prompt and that one account's Career Library never appears in another's turn.

## Alternatives considered

- Fine-tune a shared model on the transcripts. Rejected: expensive, hard to update, and against the product rule that personalization is retrieval, not shared training on private text.
- Embed the entire raw corpus. Rejected for a first slice: ~430k words, uneven quality, and unverified reuse. Curated chunks first.
- Mix guidance into `evidence_embeddings`. Rejected: that table is per-account proof about the person. Guidance must not look like their record.

## Consequences

Limmy can cite curated hiring advice while still grounding facts in the signed-in account. Operators refresh the seed and re-embed when the corpus improves. Production still needs `OPENAI_API_KEY` for embeddings and replies.
