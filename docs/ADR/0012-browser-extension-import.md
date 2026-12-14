# ADR 0012: Companion browser extension for importing a selected job description

- **Status:** Proposed. Not implemented. Needs a legal read of each board's terms before any store listing.
- **Date:** 2026-12-14

## Context

ADR 0011 reads a job URL only through a published API (Greenhouse, Lever) or a JobPosting JSON-LD block. LinkedIn, Indeed, and Workday are never fetched; the person pastes the description. People asked for a shorter path while they browse a board: select the description, send it to their own Vettyou account, and keep the original URL.

Limits that apply to any design:

- No automated crawling, no background collection, no access-control bypass, no reading pages the person did not act on.
- No auth token in extension storage or in `localStorage`. Sessions stay backend-owned (CLAUDE.md).
- The text is untrusted input, the same as a paste. It is never evidence about the person.
- Every account is isolated. The import goes only to the signed-in account.

## What the boards' own terms say (read 2026-12-14; not legal advice)

| Site | Relevant text | Consequence for an extension |
| --- | --- | --- |
| LinkedIn | User Agreement §8.2 bars software "such as crawlers, browser plugins and add-ons ... to scrape or copy the Services". The help article "Prohibited software and extensions" names extensions that copy data, including "via your interaction with the tool". | Even a click-to-copy extension is in the category LinkedIn names. The extension stays off on `linkedin.com` and `lnkd.in`. The person copies and pastes by hand, as today. |
| Indeed | Terms of Service, Site Rules: do not "access any data ... by automated means or otherwise, without permission" or access the site "through any means other than the public interfaces". Job seekers get a personal, non-commercial license. Automating Indeed Apply is prohibited. | Off on `indeed.com` until a lawyer says a user-selected copy is allowed. Manual paste stays. |
| Workday | `workday.com` site terms bar "applications that interact with our Sites without our prior written consent". Tenant career sites (`*.myworkdayjobs.com`) run under each employer's own terms. | Allowed only in the no-page-access mode below, which does not interact with the page. Needs the same legal read. |
| Greenhouse, Lever | Public job APIs exist. | No extension needed. Paste the URL; ADR 0011 reads the API. |
| Employer sites | Varies by employer. | No-page-access mode only. |

## Decision (proposed)

### Architecture

- One WebExtensions Manifest V3 codebase for Chromium (Chrome, Edge, Brave) and Firefox.
- `background` declares both `service_worker` (Chromium) and `scripts` (Firefox event page). Chromium 121+ ignores `scripts` and Firefox 121+ ignores `service_worker`, per MDN's `background` key page. Use the `browser.*` promise API with a small `chrome.*` fallback. Firefox needs `browser_specific_settings.gecko.id` and the AMO data-collection disclosure.
- One context-menu item, "Send selection to Vettyou", shown only for `contexts: ["selection"]`.
- No content scripts. No `host_permissions`. No `tabs`, `cookies`, `webRequest`, `scripting`, or `<all_urls>`.

```json
{
  "manifest_version": 3,
  "name": "Vettyou: send job description",
  "permissions": ["contextMenus"],
  "background": { "service_worker": "background.js", "scripts": ["background.js"] },
  "browser_specific_settings": { "gecko": { "id": "import@vettyou.com" } }
}
```

### Flow

1. The person selects the description and chooses the menu item. Nothing runs before that click.
2. `contextMenus.onClicked` gives `info.selectionText` and `info.pageUrl`. The extension does not read the page.
3. If the page host is LinkedIn or Indeed, the extension shows a notice and stops: "This site does not allow extensions to copy its pages. Copy the description and paste it into Vettyou."
4. Otherwise the extension caps the text at 60,000 characters (the ADR 0011 limit). It opens `https://www.vettyou.com/jobs#import=<base64url JSON {text, url}>` with `tabs.create`, which needs no `tabs` permission.
5. The Vettyou jobs page reads the fragment once and clears it with `history.replaceState`. The fragment is never sent to Vercel or Render. The page fills the description and URL fields and shows "Imported from <host>. Review it before you generate." The page does not submit by itself.
6. The person presses "Generate Application Package". The Angular app posts the existing `POST /api/v1/jobs {body, sourceUrl}` with its own session cookie and CSRF header. V24 normalizes the URL, strips tracking, and dedupes per account on canonical URL plus content hash. Retrieval method stays `paste`.
7. If the person is signed out, the existing auth guard sends them to sign in. The page holds the import in `sessionStorage` (posting text, not a credential) and clears it once the form is filled.

### Authentication

- The extension never holds a session, token, or cookie. The web app is the only authenticated client, so CSRF, session timeout, and account isolation stay as they are.
- Rejected: calling `/api/v1/jobs` from the extension with `credentials: "include"`. It needs a host permission for vettyou.com. The CSRF cookie would have to be read, which needs `cookies` or a content script. SameSite behavior for extension-origin requests also differs between Chromium and Firefox.
- Rejected: an extension API key or OAuth device flow. It is a new credential type to issue, store, rotate, and revoke, for a feature that a first-party tab already covers.

### Selection text limits

- Chromium replaces line breaks in `info.selectionText` with spaces (crbug 116429). Firefox behavior must be checked in the spike before relying on it. The reader handles flattened text, and requirement quotes are still checked against the saved text. Headings in `structured.md` will be poorer for a flattened import.
- Keeping line breaks needs `activeTab` plus `scripting` to run `getSelection().toString()` in the page on the click. That is page interaction, which LinkedIn and Workday's terms address. If added, it should be an opt-in per host, never on LinkedIn or Indeed, and listed as a separate permission in the store description.

## Alternatives considered

- **Content script on job boards that adds an "Import" button.** Rejected. It modifies the board's page (LinkedIn §8.2 bars overlays), needs host permissions on every board, and reads pages before any click.
- **Background capture of visited postings.** Rejected. This is background collection.
- **Server-side fetch of LinkedIn, Indeed, or Workday URLs with the person's cookies.** Rejected. It bypasses access controls and moves the person's session off their device.
- **Bookmarklet.** No install, but it runs page script and reads the DOM on every board, including LinkedIn. Its CSP behavior also varies. Not better than the menu.
- **Native share target (PWA `share_target`).** Worth a later look on mobile. Desktop browsers do not expose a share menu for selected text.

## Consequences

- The extension helps most on employer and Workday pages. On LinkedIn and Indeed it only explains the manual paste. The page is honest about that.
- No backend change is needed: `POST /api/v1/jobs` with `sourceUrl` already exists. The Angular jobs page needs a fragment reader, a `sessionStorage` hand-off across sign-in, and the "Imported from" notice. Each needs a spec.
- Any site can link to `vettyou.com/jobs#import=...` and prefill the form. It cannot submit. The notice shows the claimed host, and the person decides. The import is a paste: untrusted and never evidence.
- The posting text can end up in browser history until `replaceState` runs. It is public posting text, not account data.
- Store listings: the Chrome Web Store charges a one-time developer fee. That is a purchase and needs the owner's approval before anyone registers. Firefox AMO listing is free.
- Implementation order if accepted: Angular fragment reader and spec, then the extension in a separate `extension/` folder with no build step, then manual tests on Chromium and Firefox against synthetic accounts, then the legal read, then listings.
