ALTER TABLE knowledge_entries DROP CONSTRAINT knowledge_entries_source_type_check;

ALTER TABLE knowledge_entries ADD CONSTRAINT knowledge_entries_source_type_check CHECK (source_type IN (
    'certification', 'skill', 'resume', 'cover_letter', 'documentation', 'github_readme', 'accomplishment', 'interview', 'award', 'summary'
));
