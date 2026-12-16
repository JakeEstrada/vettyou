UPDATE evidence_claims
SET status = 'approved', updated_at = CURRENT_TIMESTAMP
WHERE status = 'candidate';
