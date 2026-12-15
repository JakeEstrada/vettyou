import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, ElementRef, inject, signal, viewChild } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { LimmyApi, LimmyTurn } from '../../core/api/limmy-api';
import { Session, messageOf } from '../../core/auth/session';
import { HallPlayer } from './hall-player';
import { LimmyFigure, LimmyMood } from './limmy-figure';

interface SpeechAlternative {
  transcript: string;
}

interface SpeechResult {
  isFinal: boolean;
  readonly length: number;
  [index: number]: SpeechAlternative;
}

interface SpeechResultEvent {
  results: ArrayLike<SpeechResult>;
}

interface SpeechErrorEvent {
  error: string;
}

interface SpeechRecognizer {
  lang: string;
  continuous: boolean;
  interimResults: boolean;
  onresult: ((event: SpeechResultEvent) => void) | null;
  onerror: ((event: SpeechErrorEvent) => void) | null;
  onend: (() => void) | null;
  start: () => void;
  stop: () => void;
}

@Component({
  selector: 'app-limmy-page',
  imports: [ReactiveFormsModule, RouterLink, LimmyFigure],
  templateUrl: './limmy-page.html',
  styleUrl: './limmy-page.scss',
})
export class LimmyPage {
  protected readonly session = inject(Session);

  private readonly api = inject(LimmyApi);

  private readonly player = inject(HallPlayer);

  private readonly box = viewChild<ElementRef<HTMLTextAreaElement>>('box');

  private ear: SpeechRecognizer | null = null;

  private capture = '';

  private deliver = false;

  private playToken = 0;

  readonly draft = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(1000)] });

  readonly lines = signal<LimmyTurn[]>([]);

  readonly hall = signal(true);

  readonly busy = signal(false);

  readonly listening = signal(false);

  readonly speaking = signal(false);

  readonly error = signal('');

  readonly heard = signal(this.canHear());

  readonly mood = computed<LimmyMood>(() => {
    if (this.listening()) {
      return 'listen';
    }
    if (this.speaking()) {
      return 'talk';
    }
    if (this.busy()) {
      return 'think';
    }
    return 'idle';
  });

  readonly caption = computed(() => {
    switch (this.mood()) {
      case 'listen':
        return 'Listening…';
      case 'think':
        return 'Limmy is thinking…';
      case 'talk':
        return 'Limmy is speaking…';
      default:
        return 'Limmy is here.';
    }
  });

  onEnter(event: Event): void {
    if (!(event instanceof KeyboardEvent) || event.shiftKey || event.isComposing) {
      return;
    }
    event.preventDefault();
    this.send();
  }

  send(): void {
    this.draft.markAsTouched();
    const message = this.draft.value.trim();
    this.deliver = false;
    this.stopEar();
    if (!message || this.busy()) {
      return;
    }
    this.ask(message);
  }

  protected listen(): void {
    if (this.listening()) {
      this.deliver = this.capture.trim().length > 0;
      this.stopEar();
      return;
    }
    const Recognizer = speechRecognizer();
    if (!Recognizer) {
      this.error.set('This browser cannot hear you. Type instead, and he will still say the reply.');
      return;
    }
    this.error.set('');
    this.capture = '';
    this.deliver = true;
    const ear = new Recognizer();
    ear.lang = 'en-US';
    ear.continuous = false;
    ear.interimResults = true;
    ear.onresult = (event) => {
      let text = '';
      for (let index = 0; index < event.results.length; index += 1) {
        text += event.results[index]?.[0]?.transcript ?? '';
      }
      this.capture = text;
      this.draft.setValue(text);
    };
    ear.onerror = (event) => {
      if (event.error === 'aborted' || event.error === 'no-speech') {
        return;
      }
      this.deliver = false;
      if (event.error === 'not-allowed' || event.error === 'service-not-allowed') {
        this.error.set('Allow the microphone, then press Talk again.');
        return;
      }
      this.error.set('Limmy could not hear that. Type it instead.');
    };
    ear.onend = () => {
      this.listening.set(false);
      this.ear = null;
      const text = this.capture.trim();
      this.capture = '';
      const send = this.deliver;
      this.deliver = false;
      if (send && text && !this.busy()) {
        this.ask(text);
      }
    };
    this.ear = ear;
    this.listening.set(true);
    try {
      ear.start();
    } catch {
      this.listening.set(false);
      this.ear = null;
      this.deliver = false;
      this.error.set('Limmy could not hear that. Type it instead.');
    }
  }

  protected onHall(event: Event): void {
    this.hall.set((event.target as HTMLInputElement).checked);
  }

  private ask(message: string): void {
    this.deliver = false;
    this.error.set('');
    this.busy.set(true);
    this.speaking.set(false);
    this.player.arm();
    this.player.stop();
    const earlier = this.lines().slice(-8);
    this.api.chat(message, earlier).subscribe({
      next: (reply) => {
        this.lines.update((lines) => [...lines, { from: 'you', text: message }, { from: 'limmy', text: reply.reply }]);
        this.draft.setValue('');
        this.busy.set(false);
        this.box()?.nativeElement.focus();
        if (reply.audio) {
          void this.play(reply.audio, this.hall());
        } else {
          this.error.set('Limmy answered in the chat, but his voice did not come back.');
        }
      },
      error: (error: unknown) => {
        this.busy.set(false);
        if (error instanceof HttpErrorResponse && error.status === 401) {
          this.session.clear();
        }
        this.error.set(messageOf(error));
      },
    });
  }

  private async play(audio: string, hall: boolean): Promise<void> {
    const token = ++this.playToken;
    this.speaking.set(true);
    try {
      const bytes = Uint8Array.from(atob(audio), (char) => char.charCodeAt(0));
      await this.player.play(bytes.buffer, hall);
    } catch {
      if (token === this.playToken) {
        this.error.set('Limmy answered, but this browser did not play the sound.');
      }
    } finally {
      if (token === this.playToken) {
        this.speaking.set(false);
      }
    }
  }

  private stopEar(): void {
    const ear = this.ear;
    this.listening.set(false);
    if (!ear) {
      return;
    }
    try {
      ear.stop();
    } catch {
      this.ear = null;
    }
  }

  private canHear(): boolean {
    return speechRecognizer() !== null;
  }
}

function speechRecognizer(): (new () => SpeechRecognizer) | null {
  const browser = window as Window & {
    SpeechRecognition?: new () => SpeechRecognizer;
    webkitSpeechRecognition?: new () => SpeechRecognizer;
  };
  return browser.SpeechRecognition ?? browser.webkitSpeechRecognition ?? null;
}
