import { COACH_FALLBACK, coachAnswer } from './mailbox-coach-answers';

describe('mailbox coach answers', () => {
  it('explains IMAP and passwords in plain words and points at a field', () => {
    expect(coachAnswer('What is IMAP?')).toEqual(
      expect.objectContaining({ text: expect.stringContaining('email apps read your inbox'), spot: 'intro' }),
    );
    expect(coachAnswer('Which password do I use?').spot).toBe('password');
    expect(coachAnswer('What is the mail server?').spot).toBe('host');
    expect(coachAnswer('Is this safe?').spot).toBe('connect');
  });

  it('falls back when the question is off-topic', () => {
    expect(coachAnswer('What is a black hole?')).toEqual({ text: COACH_FALLBACK, spot: 'intro' });
  });
});
