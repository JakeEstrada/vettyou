ALTER TABLE evidence_embeddings
    ADD COLUMN line_tsv tsvector
    GENERATED ALWAYS AS (to_tsvector('english', line_text)) STORED;

CREATE INDEX evidence_embeddings_line_tsv_idx ON evidence_embeddings USING gin (line_tsv);
