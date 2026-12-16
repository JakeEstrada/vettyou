# ADR 0014: Limmy voice and saved chats

- **Status:** Accepted (amended 2026-12-16)
- **Date:** 2026-12-14

## Context

The corner helper answers from a fixed list when signed out. Signed in, it can call the same Limmy chat API. Separately, Limmy needs a voice and a place to keep conversations without writing the Career Library.

## Decision

`/limmy` is a signed-in chat in the observation lounge. `gpt-6.1-terra` writes one short reply. Java checks that the reply is non-empty and short enough to speak, then ElevenLabs speaks it with the configured voice. The browser plays that dry recording through a hall: early reflections and a decay, mixed under the dry voice so the words stay clear. The lounge video is the page background.

Each account can save Limmy **projects** (folders) and **threads** (conversations). Messages for a thread are stored with `user_id` scoping. A chat with a `threadId` loads the latest saved turns for that thread, then appends the new you/Limmy pair. Without a `threadId` (corner helper), the turn is not stored. Saved chats never write skills, titles, dates, metrics, credentials, or clearances onto the Career Library or a resume. He can suggest a shorter wording; the person saves any change on the Record.

The API key and the voice id stay on the server. Each turn loads that signed-in account's saved record into the prompt: profile, work, schools, projects, approved lines, answers waiting for approval, tracked applications, and saved posting titles. Rejected lines are left out. A posting is labeled as the job, not as a fact about the person. The mailbox is not loaded. Nothing is used to train a shared model. Limmy's model call sets reasoning effort to none, and the voice uses the flash model. Each account is limited to 20 messages in ten minutes. Tests stub the model and the voice so they do not spend a call. Cross-account tests cover projects, threads, and messages.

## Alternatives considered

- Speak from the browser with a built-in voice. It would not be Limmy's voice.
- Ask ElevenLabs to add the hall. The speech API returns a dry recording, and the room should stay under our control.
- Keep transcripts ephemeral forever. People need to resume a job-search conversation; saving the chat is separate from approving a Career Library line (section 10A).

## Consequences

A signed-in person can hear Limmy on `/limmy` once `ELEVENLABS_API_KEY` and the model key are set. Chats and project folders stay on that account. The resume-writing coach is still not built. The corner helper stays ephemeral and links to this page.
