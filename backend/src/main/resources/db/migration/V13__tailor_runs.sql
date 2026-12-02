CREATE TABLE tailor_runs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    posting_id UUID NOT NULL REFERENCES job_postings (id) ON DELETE CASCADE,
    status TEXT NOT NULL,
    error TEXT NOT NULL DEFAULT '',
    analysis TEXT NOT NULL DEFAULT '',
    matches TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX tailor_runs_user_id_idx ON tailor_runs (user_id);
CREATE INDEX tailor_runs_status_idx ON tailor_runs (status);

CREATE TABLE tailor_drafts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    run_id UUID NOT NULL REFERENCES tailor_runs (id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    version INTEGER NOT NULL,
    origin TEXT NOT NULL,
    bullets TEXT NOT NULL,
    findings TEXT NOT NULL DEFAULT '',
    record_score TEXT NOT NULL DEFAULT '',
    draft_score TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (run_id, version)
);

CREATE INDEX tailor_drafts_user_id_idx ON tailor_drafts (user_id);
