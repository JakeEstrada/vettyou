# ADR 0011: Read a job URL only when the site allows it

- **Status:** Accepted
- **Date:** 2026-12-14

## Context

The customer workflow starts from a job URL or a pasted description. ADR 0003 already reads pasted text and refuses any requirement that is not quoted from that text. Fetching a URL is a different step. Some boards publish a job API or JobPosting JSON-LD. LinkedIn, Indeed, and Workday commonly require a session or block automated reads. The posting must not be invented to fill a gap, and a fetch must not reach a private network.

## Decision

- `POST /api/v1/jobs/from-url` accepts one https URL. Tracking parameters and the fragment are removed. The host is classified as Greenhouse, Lever, LinkedIn, Indeed, Workday, or an employer site.
- Greenhouse is read from `boards-api.greenhouse.io`. Lever is read from `api.lever.co`. An employer site is fetched once and kept only when the HTML contains a JobPosting JSON-LD description. The page chrome is not stored.
- LinkedIn, Indeed, and Workday are not fetched. The response asks for a paste and returns the normalized URL. A later `POST /api/v1/jobs` may send that URL with the pasted text. The text is what gets read.
- Addresses are https, port 443, with no userinfo. IP literals and names that resolve to loopback, private, link-local, or carrier-grade NAT are refused before a connection. Redirects are checked the same way, up to three hops. The body is capped at 1 MB and the saved posting at 60,000 characters. A timeout, a refusal, or a short description becomes a paste request. Nothing is filled in.
- Dedup is per account and per normalized URL. The same content hash returns the saved posting and does not start another read. Different text creates the next `posting_version` and leaves the previous row, including any application snapshot that points at it, unchanged.
- `GET /api/v1/jobs/{id}/posting.md` stays the exact saved text. `GET /api/v1/jobs/{id}/structured.md` adds only fields and requirement quotes taken from that text.
- A new posting opens a draft application. It is not marked applied.

## Alternatives considered

- Scraping every public HTML page. Rejected. Navigation and third-party widgets are not the job description, and a blocked page must not be worked around.
- Overwriting the posting row when the text changes. Rejected. An applied snapshot points at that row's resume and score, and the previous wording would be lost.
- A new queue kind for fetches. Rejected for this slice. The fetch is one short request. The existing job-read worker still does the model call.

## Consequences

- A board that changes its public API will fail closed into a paste request.
- The same description pasted without a URL can still be saved twice. Dedup is the URL, not every identical paste.
- DNS is checked and then the name is connected. A rebinding between those steps is not pinned, because TLS needs the site name. Private answers are still refused.
