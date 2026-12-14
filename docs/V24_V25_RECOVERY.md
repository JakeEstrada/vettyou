# Migration V24–V25 recovery

Checked 2026-12-14, before either migration reached Neon.

## Backup and restore

A Postgres 18 custom dump of the live database was taken while Flyway was V1–V23:

`/home/jake/vettyou-backups/vettyou-neondb-pre-v24-2026-12-14.dump` (107261 bytes)

It was restored with `pg_restore --exit-on-error --no-owner --no-acl` into a throwaway `pgvector/pgvector:pg18` container on port 5438. The restored counts and the live counts, read the same minute with the same SQL, were identical:

| | Live Neon | Restored copy |
| --- | --- | --- |
| Flyway | 1–23, all successful | 1–23, all successful |
| users | 3 | 3 |
| job postings | 1 | 1 |
| tailored resumes | 1 | 1 |
| knowledge entries | 1 | 1 |
| applications, tailor runs, model calls | 0 | 0 |

The earlier dumps stay where they were: `vettyou-neondb-pre-v19-2026-12-14.dump` and `vettyou-neondb-pre-v21-2026-12-14.dump`.

## Migration round trip on the restored copy

1. The API was booted against the restored copy with an explicit datasource and a blank OpenAI key. Flyway applied V24 and V25 in 20 ms. Counts were unchanged. The existing posting kept empty source fields and posting version 1. The existing resume became `origin = standard` with no run or draft.
2. The API was stopped and `backend/scripts/v24_v25_rollback.sql` was run. Flyway went back to 1–23. None of the 14 new columns remained. Counts were unchanged.
3. The API was booted again. Flyway applied V24 and V25 again in 33 ms. Counts were unchanged.
4. The browser test below ran against that copy. The container was then removed.

## What the migrations add

V24 adds eight columns to `job_postings` (`source_url`, `canonical_url`, `provider`, `external_job_id`, `content_hash`, `retrieved_at`, `retrieval_method`, `posting_version`) and an index on `(user_id, canonical_url)`. Old rows keep empty text and version 1.

V25 adds `posting_id`, `tailor_run_id`, and `stage` to `ai_runs`, with an index on `posting_id`, and `origin`, `tailor_run_id`, and `draft_version` to `tailored_resumes`. Old resume rows become `standard`. Both foreign keys are `ON DELETE SET NULL`, so deleting a posting or run never deletes a cost row or a resume.

Neither migration rewrites an existing value.

## Rollback

Stop the API, or roll it back to a build that does not read these columns. Then run:

```
backend/scripts/v24_v25_rollback.sql
```

It runs in one transaction. It discards posting source metadata, the stage and posting link on model-call rows, and the AI origin marker on resume versions. An AI-printed resume stays readable as a plain saved version. It does not delete users, postings, resumes, applications, evidence, or model-call rows. To move forward again, boot a build that contains the migration files and let Flyway apply them. Do not edit V24 or V25.

## Local browser check on the restored copy

Two synthetic accounts, a financial analyst and a warehouse supervisor, were registered on the restored copy. No production account was signed in.

- The jobs page showed the Standard and AI-enhanced choice and opened `/jobs/{id}/package` after Generate.
- The package page read the posting, built version 1, and showed the qualification match (95), resume coverage (96, version 1, standard), and PDF readability (8 of 8 checks) as three separate cards with their formulas.
- AI-enhanced was disabled with "Not configured on this server" because the OpenAI key was blank.
- Show evidence listed each printed bullet with its saved line, "Job write-up version 1", status confirmed, and the requirement it shows.
- The ZIP, resume PDF, structured and original job Markdown, compatibility report, and missing-qualifications file each returned 200 with the expected type.
- After an approved knowledge entry, Rematch built version 2 and kept version 1.
- The warehouse account got 404 on the analyst's package, ZIP, missing file, structured posting, latest run, and the model-call view. Its own job and application lists were empty, and the restored production posting stayed with its owner.
- A LinkedIn URL returned the paste prompt and nothing was fetched.
