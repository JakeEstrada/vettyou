-- Lines copied out of a resume repeat the job text that is already saved, so they stay as they were.
UPDATE knowledge_entries
SET status = 'approved', updated_at = CURRENT_TIMESTAMP
WHERE status = 'candidate' AND source_type <> 'resume';
