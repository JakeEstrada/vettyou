import { Injectable } from '@angular/core';

import { hallSamples } from './hall-impulse';

/** Plays Limmy's voice dry, or through a hall. The provider sends a dry recording. */
@Injectable({ providedIn: 'root' })
export class HallPlayer {
  private ctx: AudioContext | null = null;

  private source: AudioBufferSourceNode | null = null;

  /** Starts the audio graph during the click, so playback is allowed when the reply arrives. */
  arm(): void {
    const Ctx = window.AudioContext;
    if (!Ctx) {
      return;
    }
    this.ctx ??= new Ctx();
    if (this.ctx.state === 'suspended') {
      void this.ctx.resume();
    }
  }

  async play(bytes: ArrayBuffer, hall: boolean): Promise<void> {
    const Ctx = window.AudioContext;
    if (!Ctx) {
      throw new Error('This browser cannot play sound.');
    }
    this.stop();
    this.ctx ??= new Ctx();
    if (this.ctx.state === 'suspended') {
      await this.ctx.resume();
    }
    const audio = await this.ctx.decodeAudioData(bytes.slice(0));
    const source = this.ctx.createBufferSource();
    source.buffer = audio;
    this.source = source;
    if (!hall) {
      source.connect(this.ctx.destination);
    } else {
      const room = this.ctx.createConvolver();
      room.buffer = this.room();
      const dry = this.ctx.createGain();
      dry.gain.value = 0.78;
      const wet = this.ctx.createGain();
      wet.gain.value = 0.42;
      source.connect(dry);
      source.connect(room);
      dry.connect(this.ctx.destination);
      room.connect(wet);
      wet.connect(this.ctx.destination);
    }
    source.start();
    await new Promise<void>((resolve) => {
      source.onended = () => resolve();
    });
  }

  stop(): void {
    try {
      this.source?.stop();
    } catch {
      // Already stopped.
    }
    this.source = null;
  }

  private room(): AudioBuffer {
    const ctx = this.ctx!;
    const samples = hallSamples(ctx.sampleRate);
    const buffer = ctx.createBuffer(2, samples.left.length, ctx.sampleRate);
    buffer.getChannelData(0).set(samples.left);
    buffer.getChannelData(1).set(samples.right);
    return buffer;
  }
}
