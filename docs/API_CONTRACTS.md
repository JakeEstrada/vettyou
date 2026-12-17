# API Contracts

Conventions for the Vettyou REST API. Endpoint details get added here as each milestone ships. OpenAPI (springdoc) is the generated reference.

## Basics

- Base path: `/api/v1`
- JSON only, `camelCase` fields
- UUID identifiers, ISO 8601 UTC timestamps
- Every resource is scoped to the authenticated user

## Errors

```json
{
  "status": 422,
  "code": "VALIDATION_FAILED",
  "message": "Request has invalid fields",
  "fieldErrors": [{ "field": "startDate", "message": "must be before endDate" }],
  "correlationId": "c1b2..."
}
```

| Status | Meaning |
| --- | --- |
| 400 | Malformed request |
| 401 | Not authenticated |
| 403 | Authenticated but not allowed |
| 404 | Not found or not owned by caller (do not leak existence) |
| 409 | Conflict (duplicate, immutable resource, stale version) |
| 422 | Validation failed |
| 429 | Rate limited |

## Pagination

`?page=0&size=20&sort=createdAt,desc` with stable sorting. Response wraps `items`, `page`, `size`, `totalItems`.

## Async work

Slow tasks (extraction, tailoring, rendering, mail sync):

1. Client sends request with `Idempotency-Key` header.
2. Server returns `202 Accepted` with `{ "workItemId": "..." }`.
3. Client polls `GET /api/v1/work-items/{id}`.
4. Status: `queued`, `running`, `needs_review`, `completed`, `failed`.

## Endpoints

### Health

`GET /api/v1/health` — public. `200 {"status":"ok"}`.

### Accounts

Session cookie. The browser also gets an `XSRF-TOKEN` cookie and sends it back as `X-XSRF-TOKEN`.

| Method | Path | Auth | Result |
| --- | --- | --- | --- |
| POST | `/api/v1/auth/register` | public | `201` `{ "id", "email" }` and a session. `409 EMAIL_TAKEN` if the email exists. `422` for a bad email or a password outside 8–72 characters. |
| POST | `/api/v1/auth/login` | public | `200` `{ "id", "email" }` and a session. `401 UNAUTHENTICATED` with message “Email or password is incorrect”. |
| POST | `/api/v1/auth/logout` | public | `204`. Clears the session. |
| GET | `/api/v1/auth/providers` | public | `200` `{ "providers": ["google", "github", "linkedin"] }`. Only providers with both a client id and a secret are listed. |
| GET | `/api/v1/auth/social/{provider}` | public | Browser navigation. `302` to that provider, or to `{APP_FRONTEND_ORIGIN}/login?error=unavailable` when it is not configured. `provider` is `google`, `github`, or `linkedin`. |
| GET | `/api/v1/me` | session | `200` `{ "id", "email" }` for the signed-in account only. `401 UNAUTHENTICATED` when there is no session. |

Emails are stored lowercase. The response never includes the password hash. A provider sign-in stores the provider account id and can leave the password empty. Password login then stays refused. The provider access token is not stored. After the provider redirects back, the browser is sent to `/auth/continue`, which opens the resume upload for an empty account and the dashboard otherwise. A missing verified email redirects to `/login?error=email` and creates no account. Cancelling at the provider redirects to `/login?error=denied`.

### Resume import

Signed-in only. The file is untrusted text. Lines are copied under their headings. Instructions inside the file are ignored. A second upload does not duplicate a job, project, or school the account already has.

| Method | Path | Result |
| --- | --- | --- |
| POST | `/api/v1/resumes/import` | Body `{fileName, body, encoding}`. `encoding` is `text` or `base64`. `201` `{profile, jobs, projects, schools, skipped, reviewLines}`. Each added row is `{id, label}`. Profile fields that the file states are saved; blank fields on the file leave the current profile value. Jobs, projects, and schools are created from Experience, Projects, and Education headings. The response includes `kind`: `resume`, `readme`, or `cover_letter`. A file named as a readme, or a Markdown file with no resume headings, is saved as a project write-up and does not change the profile. A file named as a cover letter, or one that opens with "Dear" and has no resume headings, is saved as a `cover_letter` candidate and does not add jobs. Anything else is a resume: profile fields the file states are saved, and jobs, projects, and schools are created from those headings. A resume does not also copy each leftover sentence into a separate line the person has to approve. A Summary, Objective, Profile, or About section, or a paragraph of prose under the contact lines, is stored as a `summary` knowledge row unless the same text is already saved. When a saved job's employer is only its title (an earlier read missed the employer) and the new file has a job with that title and a named employer, the employer is filled in and `skipped` says so. No second job is added. `reviewLines` is used for a cover letter saved from the same upload. A second import of the same project or letter does not add it again. The page can send many files, one request each. `422` for a file that is not `.txt`, `.md`, `.markdown`, or `.pdf`, a PDF that is not base64, a password-protected or empty PDF, or text over 200,000 characters. |

An entry starts at a line that ends in a date or date range (`Title, Company    May 2025 – Present`). Lines under it that are not bullets, such as `City · site.com · note`, stay with that entry; for a job they are kept in its write-up. Wrapped sentences from a PDF are joined back into one line. In Education, each line that ends in a date is its own school, and `A.A.`, `B.S.`, `Associate`, `Bachelor`, etc. become the degree with the rest as the field of study.

A month is stored as the 1st of that month. A year with no month is not turned into a date; the original line stays on the job, or on the school's field of study when the school has no other field.

### Profile and experience

Signed-in only. Another account's job id returns `404 NOT_FOUND`.

| Method | Path | Result |
| --- | --- | --- |
| GET | `/api/v1/profile` | `200` name, email, phone, location, website, linkedin. Empty strings when nothing is saved yet. `email` is the address employers reply to; it can differ from the login. |
| PUT | `/api/v1/profile` | `200` the saved profile. `422` when the name is missing or the email is not an address. |
| GET | `/api/v1/experiences` | `200` list of the caller's jobs. |
| POST | `/api/v1/experiences` | `201` the job, including version 1 of the words they typed. |
| GET | `/api/v1/experiences/{id}` | `200` that job and every saved version of the words. |
| PUT | `/api/v1/experiences/{id}` | `200`. A changed write-up adds a new version. Version 1 is never overwritten. `422` when the end date is before the start date. |
| DELETE | `/api/v1/experiences/{id}` | `204`. Removes the job and every saved version of the words. |

### Education

Signed-in only. Another account's id returns `404 NOT_FOUND`.

| Method | Path | Result |
| --- | --- | --- |
| GET | `/api/v1/educations` | `200` list of the caller's schools. |
| POST | `/api/v1/educations` | `201` the saved entry. `422` when the school is missing or the end date is before the start date. |
| PUT | `/api/v1/educations/{id}` | `200` the saved entry. Same `422` rules. |
| DELETE | `/api/v1/educations/{id}` | `204`. |

### Projects and README stack

Signed-in only. Another account's project or claim id returns `404 NOT_FOUND`. The README is untrusted text. It is only matched against a fixed list of tech names, never followed.

| Method | Path | Result |
| --- | --- | --- |
| GET | `/api/v1/projects` | `200` list of `{id, name, summary, setting}`. `setting` is `professional`, `academic`, or `personal`. |
| POST | `/api/v1/projects/import` | Body `{fileName, body}`. `201` a new project built from the README: name from the first `#` heading (else the file name), summary from the first paragraph, version 1 of the README, and candidate claims for stack and built features. Same `422` rules as `/sources`. |
| GET | `/api/v1/projects/{id}` | `200` project, every README version, and every claim. |
| PUT | `/api/v1/projects/{id}` | Body `{summary, repoUrl, liveUrl, setting}`. `setting` may be omitted. When present it is `professional`, `academic`, or `personal`. `200`. The name is not editable here; it comes from the README. Academic and personal projects stay projects. They are not employment. |
| DELETE | `/api/v1/projects/{id}` | `204`. Removes the project, every README version, and every claim and decision on it. |
| POST | `/api/v1/projects/{id}/reread` | No body. `200` the project. Runs the current parser over every saved README version and adds any claims not already on the project. Existing decisions are untouched; no new version is created. |
| POST | `/api/v1/projects/{id}/sources` | Body `{fileName, body}`. Saves the text as the next README version, renames the project if the README has a `#` title, and adds a `candidate` claim for each tech name or bullet not already seen on this project. Claims the user already approved or rejected keep that status. `422` for a file name not ending in `.md`, `.markdown` or `.txt`, a body over 200,000 characters, or a body containing NUL. |
| POST | `/api/v1/evidence/{claimId}/decision` | Body `{decision: "approved" \| "rejected"}`. `200` the claim. Every decision is also recorded in `claim_decisions`. |
| GET | `/api/v1/review` | `200` this account's candidates only: README claims and knowledge entries. Each item is `{source: "claim" \| "knowledge", id, label, text, detail}`. Another account's rows are absent. Decisions stay on the claim and knowledge endpoints. |

A claim is `{id, kind, name, category, quote, lineNumber, sourceVersionId, planned, status}`. `kind` is `skill` (a tech name; `category` is language, framework, etc.) or `feature` (a bullet point describing what was built; `category` is the README section it sat under). `quote` is the exact README line (up to 1,000 characters). `planned` is true when the line or any heading above it reads like a roadmap or todo, or the bullet is an unchecked `[ ]` item. Every bullet outside code blocks becomes a feature, in README order, under its deepest heading (`README` when there is none). Table-of-contents links and duplicate bullets are skipped. Tailoring, not extraction, picks which bullets go on a resume.

### Skills

Signed-in only. Built on the fly from the caller's own data; nothing new is stored.

| Method | Path | Result |
| --- | --- | --- |
| GET | `/api/v1/skills` | `200` list of `{name, category, status, places, uses}`. `status` is `kept` (an approved project claim, or the name appears in one of the caller's job write-ups), `review` (only candidate claims), `planned` (only roadmap lines), or `rejected`. `places` counts distinct projects, jobs, and schools. Each use is `{kind: project \| job \| school, id, label, quote, status}`; `quote` is the exact line. Sorted kept, review, planned, rejected, then by places. |
| POST | `/api/v1/skills/decision` | Body `{name, decision: "approved" \| "rejected"}`. `200` the updated skill list. Approves every candidate claim with that skill name, or rejects every claim with it that is not already rejected. Each change is recorded in `claim_decisions`. `404` when the caller has no claim with that name. `422` for a blank name or another decision value. |

### Job match

Signed-in only. Another account's posting or requirement id returns `404 NOT_FOUND`. The posting is untrusted text; it is never evidence about the user, and instructions inside it are ignored (ADR 0003). Matching sends the user's job, project, and school lines (not contact details) to OpenAI; every quote it returns is checked word for word (ADR 0004).

| Method | Path | Result |
| --- | --- | --- |
| POST | `/api/v1/jobs` | Body `{body, sourceUrl?}`. `body` is the pasted posting, up to 60,000 characters. `sourceUrl` is optional and is stored with the paste; it is not fetched. `202` `{id, status: "reading", ...}` when a read starts. `200` the existing posting when that URL and the same text were already saved for this account, and no read starts. `422` for an empty body or a URL that is not https or that points at a private address. `429 RATE_LIMITED` when 3 of the caller's postings are already reading or matching. A new posting also opens a draft application. |
| POST | `/api/v1/jobs/from-url` | Body `{url}`. `202` `{outcome: "reading", posting, duplicate: false, postingVersion, provider, sourceUrl, canonicalUrl, externalJobId}` when Greenhouse, Lever, or JobPosting JSON-LD supplied a description and a read started. `200` `{outcome: "duplicate", ...}` when this account already saved that normalized URL and the same text. `200` `{outcome: "paste_required", posting: null, message}` for LinkedIn, Indeed, Workday, a refusal, or a page with no job description. The URL is returned and nothing is invented. `422` for a missing URL, a non-https URL, or a private or loopback address. Tracking parameters are removed. ADR 0011. |
| GET | `/api/v1/jobs` | `200` list of `{id, title, company, pay, preview, status, createdAt}`, newest first. `title` is the role named in the posting (not the company, never a placeholder). `pay` is copied from a salary/compensation/pay line when the posting names an amount; otherwise empty. `preview` is the start of the posting text. |
| GET | `/api/v1/jobs/{id}` | `200` `{id, title, company, pay, preview, status, reader, matcher, matchedAt, evidenceChanged, error, body, createdAt, requirements, score}`. `status` is `reading`, `matching`, `ready`, or `failed` (with a plain `error`). `reader` is `openai:<model>` or `rules` when no key is set. `matcher` is `openai:<model>`, `rules`, or empty for postings read before evidence matching. `evidenceChanged` is true when the user's saved lines changed after `matchedAt`. Requirements and score are empty until `ready`. Stored judgments are re-checked against the current lines on every GET, and the score is recomputed. |
| POST | `/api/v1/jobs/{id}/cancel-read` | `200`. Stops a `reading` or `matching` posting and marks it `failed` so the person can paste again or retry. An in-flight model call is ignored after this. `409` when the posting is not busy. `404` for another account. |
| POST | `/api/v1/jobs/{id}/read` | `202`. Reads the saved text again, replaces the requirements (answers are cleared), and matches again. `409 CONFLICT` while it is reading or matching. `429` as above. |
| POST | `/api/v1/jobs/{id}/match` | `202`. Matches the saved requirements against the user's current evidence again. Answers are kept. `409` while reading or matching. `429` as above. |
| PUT | `/api/v1/jobs/{id}/requirements/{requirementId}/answer` | Body `{answer: "meets" \| "gap" \| null}`. `200` the updated posting. `gap` ("I don't have this") is allowed on any item. `meets` is allowed only when `canMarkMet` is true (items text cannot settle, such as years or a license); otherwise `422` on `answer`. `null` clears the answer. |
| GET | `/api/v1/jobs/{id}/report.txt` | `200` `text/plain` report for sharing: score, each factor with its weight and value, both formulas, the crediting rules, every requirement with its status, weight, credit, strength, each part with its label, reason, and cited lines (and whether each line is confirmed), and the posting quote, then the posting text. `409` until the posting is `ready`. |
| GET | `/api/v1/jobs/{id}/report.pdf` | `200` `application/pdf` (inline, `vettyou-job-match-report.pdf`) with the same lines. Characters Helvetica cannot draw print as `?`. `409` until `ready`. |
| GET | `/api/v1/jobs/{id}/posting.md` | `200` `text/markdown` attachment `job.md` with the saved posting text. Available as soon as the paste is stored. `404` for another account. |
| GET | `/api/v1/jobs/{id}/structured.md` | `200` `text/markdown` attachment `job-structured.md`. Headings are copied from the saved text and from requirement quotes. A heading is omitted when the posting does not state it. This does not replace `posting.md`. `404` for another account. |
| DELETE | `/api/v1/jobs/{id}/requirements/{requirementId}` | `200` the updated posting without that requirement ("not a real requirement"). |
| DELETE | `/api/v1/jobs/{id}` | `204`. Removes the posting, its requirements, and its tailored resumes. |

A requirement is `{id, skill, kind, importance, group, category, quote, logic, status, note, answer, answeredAt, canMarkMet, weight, credit, creditIfConfirmed, strength, parts}`.

- `kind` is `qualification` or `responsibility`. `importance` is `required` or `preferred`. `group` is `required`, `responsibility`, or `preferred`.
- `quote` is copied from the posting; the reader drops any item whose quote is not found in it.
- `logic` is `any` (one part is enough, "A or B") or `all`.
- `status`:
  - `direct`: direct evidence.
  - `partial`: transferable or partial evidence.
  - `unconfirmed`: the support is only in project lines not confirmed yet.
  - `unclear`: needs clarification, such as years, a license, or eligibility.
  - `not_shown`: not evidenced in the available material.
  - `gap`: the user said "I don't have this" (an explicitly confirmed gap).
  - `met`: the user said "I meet this".
  - `hidden`: only on a tailored resume. Saved lines show it, but none of them is on the resume.
- `weight` and `credit` are what the group uses. Both are null while the item waits for an answer.
- `strength` rates the lines behind the credit, or null without credit.

A part is `{text, concept, support, status, reason, weight, sharedBy, evidence}`.

- `support` is the stored judgment: `direct`, `transferable`, `none`, or `unclear`.
- `status` is what counts now: `direct`, `transferable`, `unconfirmed`, `not_shown`, `unclear`, `changed` (a cited line was edited away), or, on a tailored resume, `hidden` (backed by a saved line the resume left off).
- `reason` says why, and for transferable parts what is not shown.
- `weight` is the part's share of its group after repeated ideas share one weight; `sharedBy` counts the items asking for the same concept.
- Each cite in `evidence` is `{kind: job \| project \| school \| skills, id, label, excerpt, line, confirmed}`. `excerpt` is word for word from `line`. `skills` cites a row of a tailored resume's skills section.

`score` is `{total, unrounded, totalIfConfirmed, unroundedIfConfirmed, factors, formula, formulaIfConfirmed, toConfirm, toAnswer, readiness, label: "Vettyou estimate", note}`.

- Each factor is `{key, label, weight, activeWeight, activeWeightIfConfirmed, value, valueIfConfirmed, how}`. Values run from 0 to 1 and carry 4 decimals.
- A factor with nothing to score has a null value and drops out of the divisor:
  - Nice to have, when the posting marks nothing preferred.
  - Readability, on the match page. It is only scored on a tailored resume.
- Weights:

  | Factor | Weight |
  | --- | --- |
  | Required qualifications | 50 |
  | Responsibilities | 15 |
  | Nice to have | 15 |
  | Evidence strength | 15 x coverage (see below) |
  | Readability | 15 x coverage, tailored resumes only |

- `total = 100 × Σ(activeWeight × value) / Σ activeWeight`, rounded half up.
  - Coverage is the coverage groups combined, to 4 decimals.
  - The formula string shows every term, the divisor, the unrounded total, and the scaled weights, so it can be added up by hand.
- `totalIfConfirmed` counts unconfirmed project lines as confirmed. `toConfirm` counts those parts, and `toAnswer` counts items waiting for an answer.
- `readiness` is `{value, checks}` for profile completeness (name, email, phone, location, a job, job dates, education). It is shown next to the score and is not part of it.
- The score is never presented as an employer ATS score.

### Tailored resumes

Signed-in only. Another account's posting or resume id returns `404 NOT_FOUND`, including a resume id under the caller's own posting. Built by Java from the caller's confirmed lines; no model call (ADR 0005). Versions are never changed after they are saved.

| Method | Path | Result |
| --- | --- | --- |
| POST | `/api/v1/jobs/{postingId}/resumes` | No body. `201` the new version (below). `409` while the posting is reading or matching, after it failed, or when another build saved the same version number at the same moment. |
| GET | `/api/v1/jobs/{postingId}/resumes` | `200` list of `{id, version, createdAt, total, origin, tailorRunId, draftVersion}`, newest first. `origin` is `standard` or `ai`. |
| GET | `/api/v1/jobs/{postingId}/resumes/{id}` | `200` the version exactly as built, with `stale` and `staleReasons` worked out now. |
| GET | `/api/v1/jobs/{postingId}/resumes/{id}/evidence` | `200` `{resumeId, version, origin, printed, potential, note}`. Each bullet is `{section, entry, text, sources}`. Each source is `{kind, sourceId, label, quote, sourceVersion, status, setting, backs, reason}`. `quote` is the saved line. `sourceVersion` names the job write-up version, project file version, knowledge entry, or school record that holds it, looked up when the page is opened. `status` is `confirmed`, `unconfirmed`, `rejected`, or `theoretical`. `potential` lists unconfirmed matches that are not printed. `404` for another account. |
| POST | `/api/v1/tailor-runs/{runId}/drafts/{version}/resume` | No body. Prints one AI draft as a new version with `origin: ai`. Java checks every bullet against the current saved lines again, renders the PDF, reads it back, and scores coverage with the same rules as a standard version. `201` the version. `409` when the run is not `ready`, the posting is not read, the saved lines changed since the draft was written, or a bullet cites a line that is not confirmed. `404` for another account's run or a missing draft. |
| GET | `/api/v1/jobs/{postingId}/resumes/{id}/resume.pdf` | `200` `application/pdf`, inline, `<Name>-resume.pdf` (`resume.pdf` without a name), `Cache-Control: private, max-age=3600`. The bytes match `pdfSha256`. |
| GET | `/api/v1/jobs/{postingId}/resumes/{id}/preview.png` | `200` `image/png` of page 1 at 100 DPI, rendered from the same PDF. Same cache header. |

A version is `{id, postingId, version, template: "ats-first", createdAt, postingTitle, postingCompany, stale, staleReasons, score, evidenceTotal, evidenceTotalIfConfirmed, requirements, readability, checks, lines, leftOff, toConfirm, skills, skillsLeftOff, suggestions, workOn, document, plainText, pages, pdfSha256, highlights, origin, tailorRunId, draftVersion}`. `tailorRunId` and `draftVersion` are null for a standard version.

- `score` and `requirements` use the job match shapes above, counting only what the resume shows. `evidenceTotal` is the match page's score when the version was built.
- `checks` are the 8 read-back checks `{key, label, passed, detail}`: `text`, `name`, `email`, `phone`, `headings`, `order`, `pages`, `characters`. `readability` is the share passed.
- `lines` are the printed bullets in the order they were picked: `{kind: job \| project, sourceId, label, text, gain, backs, reason}`. Lines that cover the posting come first, then a first line for each job, then up to three projects with two lines each, then a second line for each job. `gain` is the share of the posting the line adds (0 for a filler line or a project line a job already shows). Each of `backs` is `{requirement, part, group, support}`.
- `leftOff` uses the same shape with `reason` `space` (did not fit on one page), `not_needed`, `too_long`, or `note` (reads as a note to oneself, such as "Own practice · site.com · Lead Developer" or "Older resumes also say ...", so it is never printed). A `not_needed` line with `backs` is one that other printed lines already show. `toConfirm` lists unconfirmed project lines that would add coverage or would put one of the projects that show the most of the posting on the resume, with `reason` `confirm`.
- `skills` and `skillsLeftOff` are `{name, category, shown, asked, places}`. `shown` is the posting's spelling when it is the same product, otherwise the saved name. `asked` is true when the posting names it.
- `suggestions` are `{kind: space \| too_long \| confirm \| skills \| readability, text, line, sourceKind, sourceId}`, changes to the user's own data that would let the next version show more.
- `workOn` are `{requirement, part, group, status: not_shown \| changed \| gap \| unclear, reason}`, what the posting asks for that the resume does not claim.
- `document` is what was drawn: `{name, contact, sections: [{heading, rows: [{label, text}], entries: [{title, dates, subtitle, bullets}]}]}`. `plainText` is the text read back out of the PDF.
- `highlights` are the printed bullets that count toward the estimate, with boxes on the first-page PNG (`preview.png`, 850×1100 at 100 DPI, origin top-left): `{text, why, boxes: [{x, y, width, height}]}`. `why` names the posting parts that line shows. Empty when no scored line is on page 1.
- `staleReasons` (plain sentences) are given when the posting was matched again, is being read again, failed, or when the profile, jobs, projects, schools, skills, or answers the version used changed.

### Application package

Signed-in only. Another account's posting or resume id returns `404`. Reading the package makes no model call, builds no version, and changes no status.

| Method | Path | Result |
| --- | --- | --- |
| GET | `/api/v1/jobs/{postingId}/package?resume={id}` | `200` everything generated for the posting (below). `resume` is optional. Without it, the version frozen when the application was marked applied is used, otherwise the newest. |
| GET | `/api/v1/jobs/{postingId}/package/missing.md` | `200` `text/markdown` attachment `Missing_Qualifications.md`: requirements the confirmed record does not show, grouped by reason, and unconfirmed matching lines. It says to add a line only if the person has done it. `409` before the posting is read. |
| GET | `/api/v1/jobs/{postingId}/package.zip?resume={id}` | `200` `application/zip` with `Resume.pdf`, `Job.md` (structured), `Job_Original.md` (the exact saved text), `Compatibility_Report.pdf`, `Missing_Qualifications.md`, `Cover_Letter.md` only when the application froze an approved cover letter, and `SHA256SUMS.txt` for every other file. `409` before the posting is read or when no version exists. |

A package is `{postingId, title, company, pay, status, error, reader, matcher, source, qualification, coverage, readability, versions, selectedResumeId, missing, unconfirmedMatches, interview, evidenceChanged, staleReasons, canRegenerate, aiAvailable, aiRun, application, coverLetter, aiUsage, documents, note}`.

- `source` is `{sourceUrl, provider, externalJobId, postingVersion, retrievalMethod, contentHash}`.
- `qualification` and `coverage` are `{name, total, explanation, score, version, origin}`. `qualification` is the posting against all confirmed evidence. `coverage` is what the selected version prints and adds a readability factor, so the two have different bases. `readability` is `{passed, total, pages, checks, explanation, version}`, a count of read-back checks, not a 0–100 score. `note` says these are Vettyou estimates, not an employer's ATS score or a hiring probability, and not before-and-after numbers.
- `versions` are `{id, version, origin, createdAt, coverage, sent}`. `sent` marks the version frozen at applied.
- `interview` is `{open, answered, dismissed, waiting, approved, rejected}`. A new answer is stored as `approved`. `waiting` counts older answers still saved as candidates, which do not count.
- `canRegenerate` is true when the posting is read and either no version exists or the saved evidence changed since the newest version or the last match.
- `aiRun` is the newest tailor run `{id, status, error, drafts, latestDraft, printed}`. `printed` lists drafts already printed as versions.
- `application` is the draft or sent application `{id, status, snappedAt, sentResumeId, sentResumeVersion, sentScore}`.
- `aiUsage` is this account's model calls for this posting (the generation shape under Operator capacity), or null.
- `documents` are `{file, url, ready, note}`.

### Applications

Signed-in only. Another account's application id returns `404 NOT_FOUND`. Status will later come from the mailbox; the UI does not take a manual status. Mail does not write these rows yet.

| Method | Path | Result |
| --- | --- | --- |
| GET | `/api/v1/applications` | `200` the caller's applications, newest created first. |
| GET | `/api/v1/applications/summary` | `200` `{counts, unanswered, rejectionRate, note}`. `counts` has every status, including zeros. `unanswered` is the `no_reply` count. `rejectionRate` is rejected divided by rejected + moving forward + interview + offer + withdrawn, as a whole percent, or null when that denominator is 0. Draft, applied, and no reply are not in the denominator. `note` says the counts are statuses the account saved and do not show why an employer decided. Another account's counts are not included. |
| POST | `/api/v1/applications/history` | Body `{jobs:[{company, jobTitle, location, workArrangement, salaryMin, salaryMax, salaryCurrency, salaryUnit, employmentType, jobDescription, technicalRequirements, preferredQualifications, source, descriptionCompleteness}]}`. `200` `{imported, skipped, applications}`. Copies only stated titles, companies, salaries, and posting text into a ready posting plus a `draft` application. Skips missing titles, `reference only` rows, and duplicates. Does not run a read/match and does not change the profile. Another account cannot see the created rows. `422` when `jobs` is empty or longer than 100. |
| POST | `/api/v1/applications` | `201` the saved row and its first status event. `422` when the title is missing or `status` is not one of the values below. A `postingId` that is not the caller's posting returns `404`. `409` when that posting already has an application; open the existing one instead. Optional `coverLetterId` is stored only when status is `applied` and the id is this account's cover letter that is not rejected. Another account's id is `404`. A different source type, or a rejected letter, is `422` on `coverLetterId`. |
| PUT | `/api/v1/applications/{id}` | `200`. A changed status adds an event. Same `422` / `404` rules. |
| DELETE | `/api/v1/applications/{id}` | `204`. |

An application is `{id, postingId, title, company, location, pay, status, appliedAt, notes, createdAt, estimate, sentResumeVersion, coverLetterId, snappedAt, events}`. `title` and `company` are copied from the posting. `pay` is the amount named in the posting, or empty — never invented. Before `snappedAt`, `estimate` is the latest Vettyou estimate for the linked posting, or null. When `snappedAt` is set, `estimate` is the score saved at that moment, even if a newer resume exists, and `sentResumeVersion` is that resume's version. It is not an employer ATS score. `status` is `draft`, `applied`, `rejected`, `moving_forward`, `interview`, `offer`, `withdrawn`, or `no_reply`. Each event is `{id, status, note, createdAt}`.

### Learning

Signed-in only. Gaps are requirements on the caller's saved postings. A gap is a requirement answered `gap`, or a requirement that has parts and none of those parts are `direct` or `transferable`, and that was not answered `meets`. The same skill text is counted once per importance. The list is ordered by how many postings name it, then required before preferred. Another account's postings are not included.

| Method | Path | Result |
| --- | --- | --- |
| GET | `/api/v1/learning` | `200` `{gaps, note}`. Each gap is `{skill, importance, postings, mark}`. `mark` is null until saved. `note` says a mark is not experience and does not change a score. |
| PUT | `/api/v1/learning` | Body `{skill, importance, status}`. `status` is `interested`, `learning`, `practicing`, or `completed`. `200` the gap with `mark` set. `422` on `skill` when that skill and importance are not an open gap for this account. `422` when `status` or `importance` is not one of the values above. Saving a mark does not create a knowledge entry. |

### Limmy voice and saved chats

Signed-in only. Projects and threads are scoped by `user_id` and never write the Career Library. The reply is checked for a non-empty spoken line. Before the model call, Java loads that account's saved record into the prompt and leaves out rejected lines and mailbox text. It also retrieves a few curated public-guidance excerpts (`guidance_chunks`, ADR 0015) for the latest message and labels them as published guidance, not as facts about the person. When `threadId` is set, saved turns for that thread are used as context and the new you/Limmy pair is appended. Without `threadId`, the turn is not stored (corner helper). Speech audio, when the voice is configured, is a dry recording from the flash voice model; the hall is added in the browser. A missing model returns `503`. More than 20 messages from one account in ten minutes returns `429`.

| Method | Path | Result |
| --- | --- | --- |
| GET | `/api/v1/limmy/projects` | `200` list of `{id, name, createdAt, updatedAt}` for this account. |
| POST | `/api/v1/limmy/projects` | Body `{name}`. `201` the project. `422` when the name is blank or too long. |
| GET | `/api/v1/limmy/threads` | Optional `projectId`. `200` list of `{id, projectId, title, createdAt, updatedAt}`. Another account's threads are not returned. |
| POST | `/api/v1/limmy/threads` | Body `{projectId?, title?}`. `201` the thread. `404` when `projectId` is not this account's. |
| GET | `/api/v1/limmy/threads/{id}` | `200` thread with `messages` as `{id, from, text, createdAt}`. `404` for another account. |
| DELETE | `/api/v1/limmy/threads/{id}` | `204`. `404` for another account. |
| POST | `/api/v1/limmy/chat` | Body `{message, earlier?, threadId?}`. `earlier` is up to 8 turns of `{from, text}` where `from` is `you` or `limmy` (used only when `threadId` is omitted). `200` `{reply, audio, voice, threadId}`. `audio` is base64 mp3, or null when speech is unavailable. `voice` is `hall` or `text`. `401` signed out. `404` when `threadId` is not this account's. `422` when the message is blank, too long, or a turn is not from you or Limmy. |

### Operator capacity

Signed-in only, and only when the account email is listed in `VETTYOU_OPS_VIEWERS`. An empty list means nobody. A signed-in account that is not on the list gets `404`, the same as a missing route. Capacity and model usage have no account id. The accounts list does: each row's id is that account's tenant id.

| Method | Path | Result |
| --- | --- | --- |
| GET | `/api/v1/ops` | `200` queue, process, pool, and permit readings. `401` when signed out. `404` when the account is not a viewer. |
| GET | `/api/v1/ops/ai` | `200` `{priceVersion, note, calls, failed, promptTokens, completionTokens, estimatedCostMicros, retries, validationFailures, steps, recent, generations}`. `steps` groups calls by prompt version. That version is the step name. `recent` is the latest 20 calls. No prompt, answer, or user id. Totals are a SQL aggregate, not a load of every row. `note` says the cost is an estimate, not an invoice. Same `401` / `404` rule as `/api/v1/ops`. |
| GET | `/api/v1/ops/accounts` | `200` `{accounts}`. Each account is `{id, email, createdAt, displayName, hasPassword, providers}`. `id` is the tenant id. `displayName` is null until a name is saved. `providers` is `google`, `github`, or `linkedin`. No password hash, phone, resume, or mail. Same `401` / `404` rule as `/api/v1/ops`. |

`generations` are the 20 most recent postings with model calls, across accounts and without an account id: `{postingId, tailorRuns, calls, failed, promptTokens, completionTokens, estimatedCostMicros, embeddingCostMicros, retryCostMicros, retries, validationFailures, modelMs, spanMs, firstAt, lastAt, stages}`. `retryCostMicros` is the cost of calls that needed a retry. `spanMs` runs from the first call's start to the last call's end. Each stage is `{stage, calls, promptTokens, completionTokens, estimatedCostMicros, modelMs, validationFailures}`. Stages are `posting_read`, `evidence_match`, `tailor_match`, `tailor_write`, and `tailor_review`. Calls made before V25 have no posting and no stage.

### Mailbox

Signed-in only. One mailbox per account. The password is tested with IMAP login, then stored encrypted. It is never returned. Reading mail does not change application status until the person confirms a message.

| Method | Path | Result |
| --- | --- | --- |
| GET | `/api/v1/mail/connection` | `200` `{connected, email, host, port, verifiedAt}`. When none is saved, `connected` is false and `email` is empty. |
| POST | `/api/v1/mail/connections` | Body `{email, password, host?, port?}`. Default host `mail.privateemail.com`, port `993`. `201` the connection without `password`. `422` when login is rejected (`password`) or the host cannot be reached (`host`). `503 MAIL_NOT_READY` when `MAIL_ENCRYPTION_KEY` is missing. A second connect replaces the saved mailbox after a successful login. |
| DELETE | `/api/v1/mail/connection` | `204`. Idempotent when none is saved. Another account's mailbox is not visible or removable. Stored messages for that account are removed. Saved application statuses stay. |
| POST | `/api/v1/mail/sync` | Lists IMAP folders, then reads Applications received, Rejections, WINS, INBOX, and Sent (up to 200 newest). Skips Job listings (Indeed, Glassdoor, Monster) — those are ads, not applications. Folder name wins over phrase rules. `200` `{fetched, pending, messages}`. Does not write application status. `404` when no mailbox is connected. |
| GET | `/api/v1/mail/messages` | `200` pending messages for the caller, newest first. Another account sees none. |
| POST | `/api/v1/mail/messages/{id}/accept` | Body `{applicationId}` optional. Confirms the message. If `applicationId` is missing, uses the proposed match or creates an application from the subject and sender. Sets status from the classification when that label is an application status. `422` on `category` for `assessment`, `scheduling`, or `unknown`, which do not change an application. `200` the application. `404` when the message is not the caller's. |
| PUT | `/api/v1/mail/messages/{id}/category` | Body `{category}`. Corrects a pending label. Allowed values: `applied`, `rejected`, `moving_forward`, `interview`, `offer`, `assessment`, `scheduling`, `unknown`. Sets the classifier to `manual` and confidence to `corrected`. Does not change an application. `404` for another account. `422` when the message was already reviewed or the label is not in the list. |
| POST | `/api/v1/mail/messages/{id}/ignore` | `204`. Leaves application status unchanged. |

A pending message is `{id, sentAt, fromName, fromAddress, subject, snippet, quote, folder, section, category, reviewState, proposedApplicationId, proposedTitle, proposedCompany, confidence}`. `confidence` is `high` for a phrase match, `none` for unknown, and `corrected` after a manual label. `section` is `received`, `rejections`, `wins`, `listings`, or `other`. `quote` is copied from the message. Titles and companies are taken from a matched application or from the sender/subject, never invented.

### Agent tailoring

Signed-in only. Another account's posting or run id returns `404`. This run is separate from the unchanged one-page resume. The master record is not modified. The number is a Vettyou estimate: 1 for a supported requirement, 0.5 for partial, 0 for missing, once each. Required and preferred are separate. An empty category has `possible: null` (N/A). A draft bullet marked `unsupported` does not earn that claim.

| Method | Path | Result |
| --- | --- | --- |
| POST | `/api/v1/jobs/{id}/tailor-runs` | `202` a run with `status: analyzing`. When a run for this posting is still analyzing, writing, or reviewing, that run is returned and nothing new starts. When the posting was read by the model, its saved requirements are reused instead of reading the posting again. The page polls `GET`. |
| GET | `/api/v1/jobs/{id}/tailor-runs/latest` | `200` the newest run for this posting, or `204` when there is none. |
| GET | `/api/v1/tailor-runs/{id}` | `200` `{id, postingId, status, error, matches, records, drafts, createdAt, updatedAt}`. `matches` is the requirement table. `records` is the Vettyou estimate from the match alone (`required` / `preferred` coverage) once matching finishes; null before that. `drafts` is empty until a draft exists. |
| POST | `/api/v1/tailor-runs/{id}/cancel` | `200`. Stops a working run and keeps what finished: drafts that exist leave it `ready`, a finished match leaves it `matched`, and a run still analyzing becomes `failed` with a message. `409` when the run is not working. |
| POST | `/api/v1/tailor-runs/{id}/retry` | `202`. Only for a `failed` run. It resumes from the last finished step: `ready` with existing drafts, `matched` with a finished match, otherwise a new analysis. `409` otherwise. |
| POST | `/api/v1/tailor-runs/{id}/drafts` | `202` only when `status` is `matched`. Writes, reviews, and revises up to two times. `409` otherwise. |
| PUT | `/api/v1/tailor-runs/{id}/drafts` | Body `{bullets:[{employer, title, dates, text, sourceIds}]}`. `200` a new manual version when `status` is `ready`. `422` when a bullet changes employer, title, dates, or adds a number the cited line does not contain. |
| POST | `/api/v1/tailor-runs/{id}/drafts/{version}/review` | `202` reviews that version only and rescores it. Does not write another draft. |

`status` is `analyzing`, `matched`, `writing`, `reviewing`, `ready`, or `failed`. Each match row is `{id, group, text, quote, support, explanation, evidence:[{sourceId, text}], nearest:[{requirementId, sourceId, text, distance}]}`. `nearest` is the pgvector hint for that requirement. It is not the match. `group` is `required`, `preferred`, or `responsibility`. `support` is `supported`, `partial`, or `missing`. A draft version is `{version, origin, bullets, findings, records, draft, createdAt}`. `origin` is `writer` or `manual`. `records` is coverage of the saved lines. `draft` is coverage of that version. Each is `{required, preferred}` and each category is `{supported, partial, missing, earned, possible}`.

### Knowledge entries

Signed-in only. Another account's id returns `404`. Jobs, projects, and schools stay in their own APIs. This API is for evidence that has no other table. A new row is `approved`: the person wrote it or stored it. Only `approved` rows are added to the evidence index. Older `candidate` rows copied out of a resume stay `candidate` and are not used. A technology name is kept only when that name appears in the text, so JavaScript is not stored as Java.

| Method | Path | Result |
| --- | --- | --- |
| GET | `/api/v1/knowledge` | `200` the caller's entries, newest update first. |
| POST | `/api/v1/knowledge` | `201` an `approved` row. `422` for a bad date range, a one-word text, or a technology that is not in the text. |
| PUT | `/api/v1/knowledge/{id}` | `200`. Changing the normalized text stores the new line as `approved` and deletes embeddings for the old text. A `rejected` row keeps that status while its text is unchanged. |
| POST | `/api/v1/knowledge/{id}/decision` | Body `{decision: approved\|rejected}`. `200`. `409` when approving a row that is still `rejected`. |
| DELETE | `/api/v1/knowledge/{id}` | `204`. Deletes embeddings whose hash is the old line. |

A row is `{id, sourceType, setting, employer, title, startDate, endDate, originalText, normalizedText, technologies, status, contentHash, createdAt, updatedAt}`. `sourceType` is `certification`, `skill`, `resume`, `cover_letter`, `documentation`, `github_readme`, `accomplishment`, `interview`, `award`, or `summary`. `setting` is `professional`, `academic`, `personal`, `theoretical`, or null. A null setting is treated as professional. `theoretical` stays out of the evidence index even after approval.

### Experience-discovery interview

Signed-in only. Another account's posting or question id returns `404`. Questions come from tailor gaps (`partial` or `missing`) and from job-match rows that are `partial` or `not_shown`. The question text quotes the posting. It does not turn that quote into evidence. An answer creates an `interview` knowledge row with status `approved` and one of the four settings. It does not set the requirement answer. The posting's Vettyou estimate is computed when the posting is read, so a professional, academic, or personal answer can raise it right away. A `theoretical` answer does not. The person edits or removes the line on the Resume page.

| Method | Path | Result |
| --- | --- | --- |
| GET | `/api/v1/jobs/{id}/interview` | `200` the saved questions for this posting. |
| POST | `/api/v1/jobs/{id}/interview` | `200` the same list, after opening a question for each current gap. Answered and dismissed rows stay as they are. |
| POST | `/api/v1/jobs/{id}/interview/{questionId}/answers` | Body `{setting, originalText}`. `200` the question with `status: answered` and `knowledgeStatus: approved`. `409` when it was already answered. `422` for an empty answer or a setting outside the four labels. |
| POST | `/api/v1/jobs/{id}/interview/{questionId}/dismissal` | `200` `status: dismissed`. No knowledge row is created. `409` when the question was already answered. |

A question is `{id, postingId, requirementId, requirementText, support, question, status, setting, knowledgeEntryId, knowledgeStatus}`. `support` is `partial` or `missing`. `status` is `open`, `answered`, or `dismissed`.

