CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE evidence_embeddings (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    line_key VARCHAR(64) NOT NULL,
    kind TEXT NOT NULL,
    line_text TEXT NOT NULL,
    embedding vector(1536) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, line_key)
);

CREATE INDEX evidence_embeddings_user_id_idx ON evidence_embeddings (user_id);
CREATE INDEX evidence_embeddings_hnsw_idx ON evidence_embeddings USING hnsw (embedding vector_cosine_ops);

ALTER TABLE tailor_runs ADD COLUMN nearest TEXT NOT NULL DEFAULT '';
