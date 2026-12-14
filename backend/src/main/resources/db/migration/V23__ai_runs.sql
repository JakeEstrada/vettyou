CREATE TABLE ai_runs (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    provider TEXT NOT NULL,
    model TEXT NOT NULL,
    prompt_version TEXT NOT NULL,
    kind TEXT NOT NULL CHECK (kind IN ('chat', 'embedding')),
    status TEXT NOT NULL CHECK (status IN ('ok', 'failed')),
    prompt_tokens INTEGER,
    completion_tokens INTEGER,
    estimated_cost_micros BIGINT,
    duration_ms INTEGER NOT NULL,
    retries INTEGER NOT NULL,
    validation_failures INTEGER NOT NULL,
    error_code TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX ai_runs_user_id_idx ON ai_runs (user_id);
CREATE INDEX ai_runs_created_at_idx ON ai_runs (created_at);
