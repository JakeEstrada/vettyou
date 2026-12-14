ALTER TABLE applications
    ADD COLUMN sent_resume_id UUID REFERENCES tailored_resumes (id) ON DELETE SET NULL,
    ADD COLUMN sent_resume_version INTEGER,
    ADD COLUMN sent_score INTEGER,
    ADD COLUMN cover_letter_id UUID REFERENCES knowledge_entries (id) ON DELETE SET NULL,
    ADD COLUMN snapped_at TIMESTAMPTZ;
