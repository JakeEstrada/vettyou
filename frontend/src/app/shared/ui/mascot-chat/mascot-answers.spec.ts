import { answer, FALLBACK, SUGGESTIONS } from './mascot-answers';

describe('mascot answers', () => {
  it('answers every suggested question with something other than the fallback', () => {
    for (const question of SUGGESTIONS) {
      expect(answer(question)).not.toBe(FALLBACK);
    }
  });

  it('never calls the score an employer ATS score', () => {
    const reply = answer('Is the score an ATS score?');
    expect(reply).toContain('Vettyou estimate');
    expect(reply).toContain("not an employer's ATS score");
  });

  it('prefers the specific topic over a generic opener', () => {
    expect(answer('What is the ATS score?')).toContain('Vettyou estimate');
    expect(answer('Hi, is it free?')).toContain('free right now');
    expect(answer('Are you an AI?')).toContain("I'm not an AI");
  });

  it('matches whole words unless a stem is marked', () => {
    expect(answer('hire')).toBe(FALLBACK);
    expect(answer('What are the prices?')).toContain('free right now');
  });

  it('serves any profession and points boards to paste', () => {
    expect(answer('Does this work for a welder?')).toContain('Any line of work');
    expect(answer('Can it pull a LinkedIn job?')).toContain('paste it in');
  });

  it('admits when it has nothing', () => {
    expect(answer('What does this do?')).toContain('Vettyou turns');
    expect(answer('What is the capital of Peru?')).toBe(FALLBACK);
    expect(answer('   ')).toBe(FALLBACK);
  });
});
