# Schema

Living reference for the data model. Flyway migrations are the actual source; keep this in sync.

## Conventions

- UUID primary keys
- `user_id` on every user-owned table
- `created_at` / `updated_at` as `timestamptz` (UTC)
- Foreign keys with explicit `ON DELETE` behavior
- Sensitive secrets stored encrypted or by reference, never in plain columns

## Invariants the schema must protect

- Claims link to a specific `source_version` and span or user field.
- `source_versions` are immutable once written.
- `tailored_resumes` rows are immutable once saved. Building again adds the next version.
- Status changes go through `application_status_events` (audited).

## Tables by milestone

| Milestone | Tables |
| --- | --- |
| M0 | `users` |
| M1 so far | `profiles`, `work_experiences`, `source_versions` (V2); `educations`, `projects`, `project_source_versions`, `evidence_claims`, `claim_decisions` (V3); `resume_uploads` (V5, the text that was read, immutable) |
| M1 still to come | `source_spans`, `skills`, `skill_aliases`, `claim_source_links`, `audit_events` |
| M2 | `approved_phrases`, `resume_templates`, `base_resume_versions`, `rendered_artifacts` |
| M3 so far | `job_postings` (pasted text, `status` reading/ready/failed, `reader`, `error`) and `job_requirements` (`posting_id` cascade, `position`, `skill`, `importance` required/preferred, `category`, `quote` copied from the posting) (V6). V7: `job_postings` gains status `matching`, `matcher`, `evidence_hash` (fingerprint of the evidence lines matched), `matched_at`. `job_requirements` gains `kind` qualification/responsibility, `logic` all/any, `answer` meets/gap, `answered_at`. New `job_requirement_parts` (`user_id`, `requirement_id` cascade, `position`, `text`, `concept`, `support` direct/transferable/none/unclear, `reason`) and `job_part_evidence` (`user_id`, `part_id` cascade, `position`, `source_kind` job/project/school, `source_id`, `line`, `excerpt` word for word from `line`). The score is computed on read, not stored. V8: `profiles` gains `email` (the address employers reply to, default empty). New `tailored_resumes` (`user_id` cascade, `posting_id` cascade, `version` unique per posting, `template` ats-first, `snapshot` JSON of what was shown and why, `plain_text` read back from the PDF, `pdf` bytes, `pdf_sha256`, `sources_hash` of every source used, `total`, `matched_at`, `created_at`); rows are never updated (ADR 0005). V24 adds `source_url`, `canonical_url`, `provider`, `external_job_id`, `content_hash`, `retrieved_at`, `retrieval_method`, and `posting_version` on `job_postings`. Old rows stay empty and version 1. A changed URL is a new row. V25 adds `origin` (`standard` or `ai`, default `standard`), `tailor_run_id` (set null on delete), and `draft_version` to `tailored_resumes`. An `ai` row is a printed AI draft; its snapshot JSON lists each printed bullet with the saved lines it cites. Rollback for both is `backend/scripts/v24_v25_rollback.sql` (`docs/V24_V25_RECOVERY.md`). |
| M3 still to come | `outside_reviews`, `match_results` |
| Queue | `work_items` (V18). `user_id` cascade, `kind`, `payload`, `idempotency_key` unique per user, `status` queued/running/done/dead/cancelled, `attempts`, `max_attempts`, `locked_by`, `locked_until`, `not_before`. Claim uses `FOR UPDATE SKIP LOCKED`. V19 adds nullable `started_at` and `finished_at`, plus empty `provider_holds` and `process_samples`. Rollback is `docs/V19_RECOVERY.md`. |
| M4 so far | `applications` (`user_id` cascade, optional `posting_id` set null if the posting is deleted, `title`, `company`, `location`, `pay` amount named in the posting or empty, `status` draft/applied/rejected/moving_forward/interview/offer/withdrawn/no_reply, `applied_at`, `notes`) and `application_status_events` (`user_id` cascade, `application_id` cascade, `status`, `note`) (V9; `pay` in V10). Status can be set from a confirmed mail message. V21 adds nullable `sent_resume_id`, `sent_resume_version`, `sent_score`, `cover_letter_id`, and `snapped_at`. Those stay empty until the status first becomes `applied`. A later resume does not replace them. |
| M5 so far | `mail_connections` (`user_id` unique cascade, `email`, `host`, `port`, `secret` AES-GCM of the IMAP password, `verified_at`) (V11). `mail_sync_cursors` (`user_id`+`folder`, `uidvalidity`, `last_uid`), `mail_messages` (folder/uid, sender, subject, snippet, quote, `category`, `review_state` pending/accepted/ignored, optional proposed application), `mail_application_links` (V12). Folder names Applications Recieved / Rejections / WINS classify the message; Job Listings folders are not synced. Status is written only after confirm. |
| M5 still to come | Richer matching, sent-mail coverage beyond the last 200, classifier versions beyond `rules-1` |
| M6 | `diagnostic_snapshots` |
| Knowledge base | `knowledge_entries` (V15). Status is `candidate`, `approved`, or `rejected`. Only approved rows join the evidence index. `evidence_embeddings` gains `source_id`, `embedding_model`, and `embedding_version`. V16 adds `projects.setting` (`professional`, `academic`, or `personal`). V17 adds `evidence_embeddings.line_tsv`, an English `tsvector` generated from `line_text`. V20 adds `knowledge_entries.setting` (`professional`, `academic`, `personal`, `theoretical`, or null) and source type `interview`. A `theoretical` row stays out of the evidence index. V24 and V25 were applied, rolled back, and applied again on a restored copy of Neon before deploy. The next migration is V26. |
| Learning | `learning_marks` (V22). `user_id` cascade. `skill_key` is the lowercased requirement text. `importance` is `required` or `preferred`. `status` is `interested`, `learning`, `practicing`, or `completed`. A mark is not a knowledge entry and does not change a score. |
| Model calls | `ai_runs` (V23). `user_id` cascade. Provider, model, prompt version, kind (`chat` or `embedding`), status (`ok` or `failed`), token counts, estimated cost in micros, duration, retries, validation failures, and an error code. No prompt, answer, body, or secret column. V25 adds `posting_id` and `tailor_run_id` (both set null on delete) and `stage` (`posting_read`, `evidence_match`, `tailor_match`, `tailor_write`, `tailor_review`, or empty for older rows), so cost can be grouped per generation and per stage. |
| Interview | `interview_questions` (V20). `user_id` and `posting_id` cascade. One row per account, posting, and requirement id. `support` is `partial` or `missing`. `status` is `open`, `answered`, or `dismissed`. An answer points at a `knowledge_entries` row and does not change the posting score. |

The diagram of tables and foreign keys is `docs/ERD.md`, generated from the Flyway files.

## ERD

_Add a Mermaid ERD here once M1 tables exist._
