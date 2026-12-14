ALTER TABLE ai_runs ADD COLUMN posting_id UUID REFERENCES job_postings (id) ON DELETE SET NULL;
ALTER TABLE ai_runs ADD COLUMN tailor_run_id UUID REFERENCES tailor_runs (id) ON DELETE SET NULL;
ALTER TABLE ai_runs ADD COLUMN stage TEXT NOT NULL DEFAULT '';
CREATE INDEX ai_runs_posting_id_idx ON ai_runs (posting_id) WHERE posting_id IS NOT NULL;

ALTER TABLE tailored_resumes ADD COLUMN origin TEXT NOT NULL DEFAULT 'standard' CHECK (origin IN ('standard', 'ai'));
ALTER TABLE tailored_resumes ADD COLUMN tailor_run_id UUID REFERENCES tailor_runs (id) ON DELETE SET NULL;
ALTER TABLE tailored_resumes ADD COLUMN draft_version INTEGER;
