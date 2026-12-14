-- Reverts V25 then V24. Stop the API, or roll it back to a build without these columns, before running this.
-- It drops posting source metadata, model-call stage links, and the AI origin marker on resume versions.
-- It does not delete users, postings, resumes, applications, evidence, or model-call rows.
BEGIN;

DROP INDEX IF EXISTS ai_runs_posting_id_idx;
ALTER TABLE ai_runs DROP COLUMN IF EXISTS stage;
ALTER TABLE ai_runs DROP COLUMN IF EXISTS tailor_run_id;
ALTER TABLE ai_runs DROP COLUMN IF EXISTS posting_id;
ALTER TABLE tailored_resumes DROP COLUMN IF EXISTS draft_version;
ALTER TABLE tailored_resumes DROP COLUMN IF EXISTS tailor_run_id;
ALTER TABLE tailored_resumes DROP COLUMN IF EXISTS origin;

DROP INDEX IF EXISTS job_postings_user_canonical_idx;
ALTER TABLE job_postings DROP COLUMN IF EXISTS posting_version;
ALTER TABLE job_postings DROP COLUMN IF EXISTS retrieval_method;
ALTER TABLE job_postings DROP COLUMN IF EXISTS retrieved_at;
ALTER TABLE job_postings DROP COLUMN IF EXISTS content_hash;
ALTER TABLE job_postings DROP COLUMN IF EXISTS external_job_id;
ALTER TABLE job_postings DROP COLUMN IF EXISTS provider;
ALTER TABLE job_postings DROP COLUMN IF EXISTS canonical_url;
ALTER TABLE job_postings DROP COLUMN IF EXISTS source_url;

DELETE FROM flyway_schema_history WHERE version IN ('24', '25');

COMMIT;
