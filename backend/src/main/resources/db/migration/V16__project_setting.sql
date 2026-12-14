ALTER TABLE projects
    ADD COLUMN setting TEXT NOT NULL DEFAULT 'professional';

ALTER TABLE projects
    ADD CONSTRAINT projects_setting_check CHECK (setting IN ('professional', 'academic', 'personal'));
