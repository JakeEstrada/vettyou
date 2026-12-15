import { hallSamples } from './hall-impulse';

describe('hall impulse', () => {
  it('decays, and the two ears are not the same', () => {
    const { left, right } = hallSamples(1000, 1);
    expect(left.length).toBe(1000);
    const early = average(left, 0, 80);
    const late = average(left, 900, 1000);
    expect(early).toBeGreaterThan(late);
    expect(left[29]).not.toBe(right[29]);
  });
});

function average(samples: Float32Array, start: number, end: number): number {
  let sum = 0;
  for (let i = start; i < end; i++) {
    sum += Math.abs(samples[i]);
  }
  return sum / (end - start);
}
