# ADR 0007: Tailor a resume with four OpenAI roles, scored by Java

- **Status:** Accepted
- **Date:** 2026-12-01

## Context

The existing tailored resume (ADR 0005) prints saved lines unchanged. A second workflow needs to rewrite those lines into the employer's wording when the saved text supports it, then have a separate review catch unsupported claims. One OpenAI key serves every role. The master resume stays as the person saved it.

## Decision

- Four roles, four Chat Completions calls, one shared model from `AI_MODEL`: analyst, matcher, writer, reviewer. Each has its own instructions and JSON schema. `OpenAiClient` stays the only HTTP client.
- Java runs them in order. The posting analysis and the evidence map are saved on the run and reused for revisions. The matcher runs again only when the reviewer says evidence was overlooked.
- Java drops any requirement whose quote is not in the posting, and does not split "Python or Java" into two requirements. A citation must name a real saved line. Employer, title, dates, and numbers on a draft bullet must already be on the cited lines.
- The match table is available before a draft exists. Writing is a second step.
- The reviewer is a fresh call. It sees the posting, the fixed requirements, the original lines, and the draft. Findings are unsupported, overstated, omitted, or gap. A gap is shown to the person and is not sent back to the writer.
- Actionable findings go back to the writer, then the reviewer runs again. This stops when nothing actionable remains, or after two revision passes. Every version is kept.
- A manual edit is a new version. Reviewing that version does not start another write.
- The Vettyou estimate for this run is computed in Java: 1 for supported, 0.5 for partial, 0 for missing, once per requirement. Required and preferred are separate. An empty category is N/A. Responsibilities are matched and shown, not scored. Record coverage and draft coverage are both stored. A bullet the reviewer marks unsupported earns nothing from that claim.
- No key in the Angular build. Tests use scripted model JSON. They do not call OpenAI.

## Alternatives considered

- One model call that returns the analysis, the matches, and the draft. A bad draft would throw away a good analysis, and the person could not inspect matches first.
- Letting the writer invent a line when the reviewer finds a gap. That breaks the rule that missing experience stays missing.

## Consequences

- A full write is several slow calls. The API returns 202 and the page polls.
- The ADR 0005 resume, which does not reword lines, is unchanged and still builds on its own.
