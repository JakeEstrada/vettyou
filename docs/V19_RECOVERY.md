# Migration V19 recovery

Checked 2026-12-14 on a throwaway Postgres container (`pgvector/pgvector:pg16`). Neon was not used. The container was removed after the check.

## What V19 changes

`V19__ops_signals.sql` does four things:

1. Adds nullable `started_at` and `finished_at` to `work_items`.
2. Adds a partial index on `finished_at` for rows that have one.
3. Creates empty table `provider_holds` (in-flight model-call permits).
4. Creates empty table `process_samples` (heap, resident set, CPU, pool counts). No `user_id`, no payload, no message text.

It does not `UPDATE`, `DELETE`, or rewrite any account table. Users, profiles, jobs, projects, schools, resumes, mail, embeddings, and knowledge rows are not mentioned.

## Existing rows

A database migrated through V18 was seeded with two synthetic accounts (a nurse at County Clinic and a welder at Yard Shop), one profile and one job each, and one queued `work_items` row (`clinic-note-1`). After V19:

- Those rows were unchanged, including the queue payload, status, and attempt count.
- `started_at` and `finished_at` were null.
- `provider_holds` and `process_samples` were empty.
- An insert that lists only the original `work_items` columns still succeeded (`clinic-note-2`).

## Compatibility

Applying V19 does not require a data backfill. An older API that inserts and selects the original `work_items` columns still works, because the new columns are nullable and the new tables are unused by that API.

This API build reads and writes `started_at` and `finished_at`. It needs V19. Starting it on a database that has not applied V19 fails at those statements.

V19 does not by itself apply V15–V18. A deploy of the current build applies every migration that is not yet in `flyway_schema_history`. Those earlier migrations add tables and columns. V16 sets existing projects' `setting` to `professional` where the column is new. They do not delete account rows. This check did not read the live Neon database, so it does not say which version is already applied there.

## Rollback

Run this only on the database you intend to revert, and only if the API has been stopped or rolled back to a build that does not use the V19 columns. It drops the two columns, the index, and the two new tables. Queue rows, including their payload and status, stay. Timing stored in the dropped columns is discarded. Permits and process samples are discarded. No user, profile, resume, mail, or evidence row is deleted.

```sql
DROP TABLE IF EXISTS process_samples;
DROP TABLE IF EXISTS provider_holds;
DROP INDEX IF EXISTS work_items_finished_idx;
ALTER TABLE work_items DROP COLUMN IF EXISTS finished_at;
ALTER TABLE work_items DROP COLUMN IF EXISTS started_at;
DELETE FROM flyway_schema_history WHERE version = '19';
```

After that SQL, boot the previous API build. To move forward again, boot a build that contains `V19__ops_signals.sql` and let Flyway apply it. Do not edit the migration file.

The throwaway database confirmed this round trip: rollback removed the columns and tables, both seeded accounts and both queue payloads remained, and applying V19 again left those payloads in place with null timestamps.

## Production backup before V15–V20

Checked before this deploy. The live Neon database was Postgres 18.7 and Flyway had applied V1 through V14. V15 through V20 were not applied. Installed extensions were `plpgsql` and `vector`.

`pg_dump` 16 cannot read that server. The backup was taken with `pg_dump` 18, custom format, `--no-owner --no-acl`, to a file outside this repository:

`/home/jake/vettyou-backups/vettyou-neondb-pre-v19-2026-12-14.dump` (73821 bytes).

`pg_restore --list` showed the `vector` extension and table data for every public table, including `users`, `job_postings`, and `tailored_resumes`. The archive was restored with `pg_restore --exit-on-error` into a throwaway `pgvector/pgvector:pg18` container, which was then removed. Restored counts matched the live database: Flyway versions 1–14, 1 user, 1 job posting, 1 tailored resume, and 0 profiles, projects, work experiences, and applications.

That dump is the recovery for the whole database. The V19 SQL above reverts only V19. Restoring the dump is how to put the database back to the V14 state, including the existing account, posting, and resume. V16 adds `projects.setting` with default `professional`. There are no project rows, so that default does not rewrite any saved project. None of V15–V20 delete account rows.
