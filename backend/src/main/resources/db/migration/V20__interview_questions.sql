ALTER TABLE knowledge_entries DROP CONSTRAINT knowledge_entries_source_type_check;

ALTER TABLE knowledge_entries ADD CONSTRAINT knowledge_entries_source_type_check CHECK (source_type IN (
    'certification', 'skill', 'resume', 'cover_letter', 'documentation', 'github_readme', 'accomplishment', 'interview'
));

ALTER TABLE knowledge_entries ADD COLUMN setting TEXT;

ALTER TABLE knowledge_entries ADD CONSTRAINT knowledge_entries_setting_check
    CHECK (setting IS NULL OR setting IN ('professional', 'academic', 'personal', 'theoretical'));

CREATE TABLE interview_questions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    posting_id UUID NOT NULL REFERENCES job_postings (id) ON DELETE CASCADE,
    requirement_id TEXT NOT NULL,
    requirement_text TEXT NOT NULL,
    support TEXT NOT NULL,
    question TEXT NOT NULL,
    status TEXT NOT NULL,
    setting TEXT,
    knowledge_entry_id UUID REFERENCES knowledge_entries (id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT interview_questions_support_check CHECK (support IN ('partial', 'missing')),
    CONSTRAINT interview_questions_status_check CHECK (status IN ('open', 'answered', 'dismissed')),
    CONSTRAINT interview_questions_setting_check CHECK (
        setting IS NULL OR setting IN ('professional', 'academic', 'personal', 'theoretical')
    ),
    UNIQUE (user_id, posting_id, requirement_id)
);

CREATE INDEX interview_questions_user_id_idx ON interview_questions (user_id);
CREATE INDEX interview_questions_posting_id_idx ON interview_questions (posting_id);
