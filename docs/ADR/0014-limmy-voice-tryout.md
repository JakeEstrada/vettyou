# ADR 0014: Limmy voice tryout

- **Status:** Accepted
- **Date:** 2026-12-14

## Context

The corner helper answers from a fixed list and says so. The resume-writing coach in blueprint section 10A is still planned: it has to trace every line to the person's own words before anything is saved. Separately, Limmy needs a voice so a signed-in person can try talking with him.

## Decision

`/limmy` is a signed-in chat. `gpt-6.1-terra` writes one short reply, because `gpt-5-mini` was shut down. The rest of the product still uses `AI_MODEL` until that variable is changed. Java checks that the reply is non-empty and short enough to speak, then ElevenLabs speaks it with the configured voice. The browser plays that dry recording through a hall: early reflections and a decay, mixed under the dry voice so the words stay clear.

The API key and the voice id stay on the server. The chat text is not stored. Each turn loads that signed-in account's saved record into the prompt: profile, work, schools, projects, approved lines, answers waiting for approval, tracked applications, and saved posting titles. Rejected lines are left out. A posting is labeled as the job, not as a fact about the person. The mailbox is not loaded. Nothing is written, and nothing is used to train a shared model. He can suggest a shorter wording of a line the person already saved, and he can say when a fact repeats. He does not save that suggestion, and he does not change an application. Limmy's model call sets reasoning effort to none, and the voice uses the flash model, so a spoken reply returns sooner. The corner helper stays the fixed list. Each account is limited to 20 messages in ten minutes. Tests stub the model and the voice so they do not spend a call.

## Alternatives considered

- Speak from the browser with a built-in voice. It would not be Limmy's voice.
- Ask ElevenLabs to add the hall. The speech API returns a dry recording, and the room should stay under our control.
- Save the transcript now. Section 10A needs a source version and an approval step before a conversation can become a resume line. That is a later milestone.

## Consequences

A signed-in person can hear Limmy on `/limmy` once `ELEVENLABS_API_KEY` and the model key are set. He answers from that account's saved record. He can suggest a shorter wording and point out a repeated fact. The person saves any change on the Record. Enter sends a typed line. Talk uses the browser's microphone and sends those words. He moves on the page while he listens, thinks, and speaks. Each message spends one model call and one speech call. The resume-writing coach is still not built. The corner helper stays the fixed list and links to this page.
