# ADR 0013: Sign in with Google, GitHub, or LinkedIn

- **Status:** Accepted
- **Date:** 2026-12-14

## Context

Accounts are an email and a password, with a server session cookie. People asked to sign in with Google, GitHub, or LinkedIn instead. The API and the site are on different hosts in production, and the site proxies `/api` to the API, so the provider has to send the browser back to the site, not to the API's own host.

## Decision

- Spring Security's OAuth2 client handles the provider redirect. The start path is `/api/v1/auth/oauth/{provider}` and the callback is `/api/v1/auth/oauth/callback/{provider}`, both under `/api` so the existing proxy reaches the API.
- A provider is off until both its client id and secret are set. Nothing is hardcoded.
- The callback reads a verified email and the provider's account id, then opens the same server session a password login uses. The access token is not stored.
- Google and LinkedIn use OpenID Connect (`openid`, `profile`, `email`). GitHub uses `read:user` and `user:email`, and only a verified address from GitHub's email list is accepted. Profile, contacts, and mailboxes are not read. The name from the provider is not saved.
- A known provider account id signs into that Vettyou account. A new verified email joins the password account with the same address, or creates an account with no password. An unverified or missing email creates nothing.
- Afterward the browser goes to `/auth/continue` on `APP_FRONTEND_ORIGIN`. An empty account opens the resume upload. An account that already has a record opens the dashboard.
- `APP_FRONTEND_ORIGIN` must be the exact origin the person has open, with no path. A bad value falls back to `http://localhost:4200`.

## Alternatives considered

- Storing the provider token for later API calls. Sign-in does not need it, and keeping it would widen the data we hold.
- Putting the callback on the API host (`vettyou.onrender.com`). The session cookie is for the site the browser is on (`www.vettyou.com`), and `/api` is already proxied there.
- A separate account per provider. The same person would then have two resumes. Joining on a verified email keeps one account.

## Consequences

- Each provider app has to list the callback URL for every origin in use. Local and production are different apps or different redirect URLs on the same app.
- Password signup still does not prove the person owns the email. A later verified provider login with that email joins that account. That is the same trust as the email they typed at signup.
- The account email stays the one from the first sign-in. A later change of address at the provider does not rename the account.
- Provider-only accounts have no password. Password login stays refused until they set one, which this slice does not add.
