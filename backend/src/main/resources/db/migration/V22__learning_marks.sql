CREATE TABLE learning_marks (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    skill_key TEXT NOT NULL,
    importance TEXT NOT NULL CHECK (importance IN ('required', 'preferred')),
    status TEXT NOT NULL CHECK (status IN ('interested', 'learning', 'practicing', 'completed')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, skill_key, importance)
);

CREATE INDEX learning_marks_user_id_idx ON learning_marks (user_id);
