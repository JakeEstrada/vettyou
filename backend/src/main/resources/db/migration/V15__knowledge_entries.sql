CREATE TABLE knowledge_entries (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    source_type TEXT NOT NULL,
    employer TEXT NOT NULL DEFAULT '',
    title TEXT NOT NULL DEFAULT '',
    start_date DATE,
    end_date DATE,
    original_text TEXT NOT NULL,
    normalized_text TEXT NOT NULL,
    technologies TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL,
    content_hash VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT knowledge_entries_source_type_check CHECK (source_type IN (
        'certification', 'skill', 'resume', 'cover_letter', 'documentation', 'github_readme', 'accomplishment'
    )),
    CONSTRAINT knowledge_entries_status_check CHECK (status IN ('candidate', 'approved', 'rejected'))
);

CREATE INDEX knowledge_entries_user_id_idx ON knowledge_entries (user_id);
CREATE INDEX knowledge_entries_user_status_idx ON knowledge_entries (user_id, status);

ALTER TABLE evidence_embeddings
    ADD COLUMN source_id UUID,
    ADD COLUMN embedding_model TEXT NOT NULL DEFAULT '',
    ADD COLUMN embedding_version TEXT NOT NULL DEFAULT '';
