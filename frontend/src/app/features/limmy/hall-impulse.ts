/** A short hall: early reflections, then a decay. Deterministic so the same room plays every time. */
export function hallSamples(sampleRate: number, seconds = 2.4): { left: Float32Array; right: Float32Array } {
  const length = Math.max(1, Math.floor(sampleRate * seconds));
  const left = new Float32Array(length);
  const right = new Float32Array(length);
  for (let i = 0; i < length; i++) {
    const t = i / sampleRate;
    const env = Math.exp((-3 * t) / seconds);
    left[i] = noise(i) * env;
    right[i] = noise(i + 17) * env;
  }
  reflect(left, sampleRate, 0.029, 0.55);
  reflect(right, sampleRate, 0.037, 0.5);
  reflect(left, sampleRate, 0.061, 0.32);
  reflect(right, sampleRate, 0.078, 0.28);
  return { left, right };
}

function reflect(channel: Float32Array, sampleRate: number, atSeconds: number, amount: number): void {
  const index = Math.floor(atSeconds * sampleRate);
  if (index >= 0 && index < channel.length) {
    channel[index] += amount;
  }
}

function noise(index: number): number {
  const value = Math.sin(index * 12.9898) * 43758.5453;
  return (value - Math.floor(value)) * 2 - 1;
}
