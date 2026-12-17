-- Curated public hiring guidance for Limmy RAG. Not scoped by user_id. Never evidence about a person.

CREATE TABLE guidance_chunks (
    id UUID PRIMARY KEY,
    chunk_key VARCHAR(64) NOT NULL UNIQUE,
    topic TEXT NOT NULL,
    title TEXT NOT NULL,
    channel TEXT NOT NULL,
    url TEXT NOT NULL,
    quote TEXT NOT NULL,
    source_note TEXT NOT NULL DEFAULT '',
    quote_tsv tsvector GENERATED ALWAYS AS (to_tsvector('english', quote)) STORED,
    embedding vector(1536),
    embedding_model TEXT,
    embedding_version TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX guidance_chunks_topic_idx ON guidance_chunks (topic);
CREATE INDEX guidance_chunks_tsv_idx ON guidance_chunks USING gin (quote_tsv);
CREATE INDEX guidance_chunks_hnsw_idx ON guidance_chunks USING hnsw (embedding vector_cosine_ops)
    WHERE embedding IS NOT NULL;
