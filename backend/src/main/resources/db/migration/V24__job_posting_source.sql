ALTER TABLE job_postings ADD COLUMN source_url TEXT NOT NULL DEFAULT '';
ALTER TABLE job_postings ADD COLUMN canonical_url TEXT NOT NULL DEFAULT '';
ALTER TABLE job_postings ADD COLUMN provider TEXT NOT NULL DEFAULT '';
ALTER TABLE job_postings ADD COLUMN external_job_id TEXT NOT NULL DEFAULT '';
ALTER TABLE job_postings ADD COLUMN content_hash TEXT NOT NULL DEFAULT '';
ALTER TABLE job_postings ADD COLUMN retrieved_at TIMESTAMPTZ;
ALTER TABLE job_postings ADD COLUMN retrieval_method TEXT NOT NULL DEFAULT '';
ALTER TABLE job_postings ADD COLUMN posting_version INTEGER NOT NULL DEFAULT 1;

CREATE INDEX job_postings_user_canonical_idx ON job_postings (user_id, canonical_url);
