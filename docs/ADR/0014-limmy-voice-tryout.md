# ADR 0014: Limmy voice tryout

- **Status:** Accepted
- **Date:** 2026-12-14

## Context

The corner helper answers from a fixed list and says so. The resume-writing coach in blueprint section 10A is still planned: it has to trace every line to the person's own words before anything is saved. Separately, Limmy needs a voice so a signed-in person can try talking with him.

## Decision

`/limmy` is a signed-in chat. `gpt-6.1-terra` writes one short reply, because `gpt-5-mini` was shut down. The rest of the product still uses `AI_MODEL` until that variable is changed. Java checks that the reply is non-empty and short enough to speak, then ElevenLabs speaks it with the configured voice. The browser plays that dry recording through a hall: early reflections and a decay, mixed under the dry voice so the words stay clear.

The API key and the voice id stay on the server. The chat text is not stored. The tryout does not read the resume, does not propose bullets, and does not change an application. The corner helper stays the fixed list. Each account is limited to 20 messages in ten minutes. Tests stub the model and the voice so they do not spend a call.

## Alternatives considered

- Speak from the browser with a built-in voice. It would not be Limmy's voice.
- Ask ElevenLabs to add the hall. The speech API returns a dry recording, and the room should stay under our control.
- Save the transcript now. Section 10A needs a source version and an approval step before a conversation can become a resume line. That is a later milestone.

## Consequences

A signed-in person can hear Limmy on `/limmy` once `ELEVENLABS_API_KEY` and the model key are set. Each message spends one model call and one speech call. The resume-writing coach is still not built.
