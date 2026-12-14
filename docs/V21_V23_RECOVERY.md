# Migration V21–V23 recovery

Checked 2026-12-14. V21 and V22 were applied, rolled back, and applied again on a throwaway `pgvector/pgvector:pg16` container by `backend/scripts/v21_v22_recover.py`. Seeded nurse and welder rows were unchanged. New snapshot columns were null. `learning_marks` was empty. The container was removed. V23 is a new empty table and does not rewrite account rows.

Neon was not used for that round trip. A separate Postgres 18 custom dump of the live database, taken while Flyway was V1–V20, was restored with `pg_restore --exit-on-error` into a throwaway `pgvector/pgvector:pg18` container. Restored counts matched the live database: Flyway 1–20 all successful, 3 users, 1 user created before 2026-12-14 08:00 UTC, 1 job posting, 1 tailored resume, 0 applications. The archive is outside the repository:

`/home/jake/vettyou-backups/vettyou-neondb-pre-v21-2026-12-14.dump` (95935 bytes).

The earlier dump stays in place:

`/home/jake/vettyou-backups/vettyou-neondb-pre-v19-2026-12-14.dump` (73821 bytes).

## What the migrations add

V21 adds nullable `sent_resume_id`, `sent_resume_version`, `sent_score`, `cover_letter_id`, and `snapped_at` on `applications`. It does not backfill. Production had 0 applications when the dump was taken, so there is nothing to rewrite.

V22 creates empty `learning_marks`.

V23 creates empty `ai_runs`. The table has no prompt, answer, body, or secret column.

## Rollback

Stop or roll back the API to a build that does not read these columns, then run this on the database you mean to revert. It discards snapshot values, learning marks, and model-call metadata. It does not delete users, postings, resumes, or evidence.

```sql
DROP TABLE IF EXISTS ai_runs;
DROP TABLE IF EXISTS learning_marks;
ALTER TABLE applications DROP COLUMN IF EXISTS snapped_at;
ALTER TABLE applications DROP COLUMN IF EXISTS cover_letter_id;
ALTER TABLE applications DROP COLUMN IF EXISTS sent_score;
ALTER TABLE applications DROP COLUMN IF EXISTS sent_resume_version;
ALTER TABLE applications DROP COLUMN IF EXISTS sent_resume_id;
DELETE FROM flyway_schema_history WHERE version IN ('21', '22', '23');
```

Boot the previous API build after that SQL. To move forward again, boot a build that contains the migration files and let Flyway apply them. Do not edit V21, V22, or V23.
