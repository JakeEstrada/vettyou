# Entity relationships

Generated from the Flyway migrations V1–V24; the V25 references were added by hand. The migrations remain the source of truth.

```mermaid
erDiagram
  users {
    uuid id
  }
  profiles {
    uuid id
  }
  work_experiences {
    uuid id
  }
  source_versions {
    uuid id
  }
  educations {
    uuid id
  }
  projects {
    uuid id
  }
  project_source_versions {
    uuid id
  }
  evidence_claims {
    uuid id
  }
  claim_decisions {
    uuid id
  }
  resume_uploads {
    uuid id
  }
  job_postings {
    uuid id
  }
  job_requirements {
    uuid id
  }
  job_requirement_parts {
    uuid id
  }
  job_part_evidence {
    uuid id
  }
  tailored_resumes {
    uuid id
  }
  applications {
    uuid id
  }
  application_status_events {
    uuid id
  }
  mail_connections {
    uuid id
  }
  mail_sync_cursors {
    uuid id
  }
  mail_messages {
    uuid id
  }
  mail_application_links {
    uuid id
  }
  tailor_runs {
    uuid id
  }
  tailor_drafts {
    uuid id
  }
  evidence_embeddings {
    uuid id
  }
  knowledge_entries {
    uuid id
  }
  work_items {
    uuid id
  }
  provider_holds {
    uuid id
  }
  process_samples {
    uuid id
  }
  interview_questions {
    uuid id
  }
  learning_marks {
    uuid id
  }
  ai_runs {
    uuid id
  }
  users ||--o{ profiles : references
  users ||--o{ work_experiences : references
  users ||--o{ source_versions : references
  work_experiences ||--o{ source_versions : references
  users ||--o{ educations : references
  users ||--o{ projects : references
  users ||--o{ project_source_versions : references
  projects ||--o{ project_source_versions : references
  users ||--o{ evidence_claims : references
  projects ||--o{ evidence_claims : references
  project_source_versions ||--o{ evidence_claims : references
  users ||--o{ claim_decisions : references
  evidence_claims ||--o{ claim_decisions : references
  users ||--o{ resume_uploads : references
  users ||--o{ job_postings : references
  users ||--o{ job_requirements : references
  job_postings ||--o{ job_requirements : references
  users ||--o{ job_requirement_parts : references
  job_requirements ||--o{ job_requirement_parts : references
  users ||--o{ job_part_evidence : references
  job_requirement_parts ||--o{ job_part_evidence : references
  users ||--o{ tailored_resumes : references
  job_postings ||--o{ tailored_resumes : references
  users ||--o{ applications : references
  job_postings ||--o{ applications : references
  users ||--o{ application_status_events : references
  applications ||--o{ application_status_events : references
  users ||--o{ mail_connections : references
  users ||--o{ mail_sync_cursors : references
  users ||--o{ mail_messages : references
  applications ||--o{ mail_messages : references
  users ||--o{ mail_application_links : references
  mail_messages ||--o{ mail_application_links : references
  applications ||--o{ mail_application_links : references
  users ||--o{ tailor_runs : references
  job_postings ||--o{ tailor_runs : references
  tailor_runs ||--o{ tailor_drafts : references
  users ||--o{ tailor_drafts : references
  users ||--o{ evidence_embeddings : references
  users ||--o{ knowledge_entries : references
  users ||--o{ work_items : references
  users ||--o{ interview_questions : references
  job_postings ||--o{ interview_questions : references
  knowledge_entries ||--o{ interview_questions : references
  users ||--o{ learning_marks : references
  users ||--o{ ai_runs : references
  job_postings ||--o{ ai_runs : references
  tailor_runs ||--o{ ai_runs : references
  tailor_runs ||--o{ tailored_resumes : references
```

Foreign keys:

- `profiles` references `users`
- `work_experiences` references `users`
- `source_versions` references `users`
- `source_versions` references `work_experiences`
- `educations` references `users`
- `projects` references `users`
- `project_source_versions` references `users`
- `project_source_versions` references `projects`
- `evidence_claims` references `users`
- `evidence_claims` references `projects`
- `evidence_claims` references `project_source_versions`
- `claim_decisions` references `users`
- `claim_decisions` references `evidence_claims`
- `resume_uploads` references `users`
- `job_postings` references `users`
- `job_requirements` references `users`
- `job_requirements` references `job_postings`
- `job_requirement_parts` references `users`
- `job_requirement_parts` references `job_requirements`
- `job_part_evidence` references `users`
- `job_part_evidence` references `job_requirement_parts`
- `tailored_resumes` references `users`
- `tailored_resumes` references `job_postings`
- `applications` references `users`
- `applications` references `job_postings`
- `application_status_events` references `users`
- `application_status_events` references `applications`
- `mail_connections` references `users`
- `mail_sync_cursors` references `users`
- `mail_messages` references `users`
- `mail_messages` references `applications`
- `mail_application_links` references `users`
- `mail_application_links` references `mail_messages`
- `mail_application_links` references `applications`
- `tailor_runs` references `users`
- `tailor_runs` references `job_postings`
- `tailor_drafts` references `tailor_runs`
- `tailor_drafts` references `users`
- `evidence_embeddings` references `users`
- `knowledge_entries` references `users`
- `work_items` references `users`
- `interview_questions` references `users`
- `interview_questions` references `job_postings`
- `interview_questions` references `knowledge_entries`
- `learning_marks` references `users`
- `ai_runs` references `users`
- `ai_runs` references `job_postings` (V25, set null on delete)
- `ai_runs` references `tailor_runs` (V25, set null on delete)
- `tailored_resumes` references `tailor_runs` (V25, set null on delete)

