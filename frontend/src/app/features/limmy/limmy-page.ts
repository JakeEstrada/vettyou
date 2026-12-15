import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { LimmyApi, LimmyTurn } from '../../core/api/limmy-api';
import { Session, messageOf } from '../../core/auth/session';
import { HallPlayer } from './hall-player';

interface SpeechResultEvent {
  results: ArrayLike<ArrayLike<{ transcript: string }>>;
}

interface SpeechRecognizer {
  lang: string;
  onresult: ((event: SpeechResultEvent) => void) | null;
  onerror: (() => void) | null;
  onend: (() => void) | null;
  start: () => void;
}

@Component({
  selector: 'app-limmy-page',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './limmy-page.html',
  styleUrl: './limmy-page.scss',
})
export class LimmyPage {
  protected readonly session = inject(Session);

  private readonly api = inject(LimmyApi);

  private readonly player = inject(HallPlayer);

  private readonly box = viewChild<ElementRef<HTMLTextAreaElement>>('box');

  readonly draft = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(1000)] });

  readonly lines = signal<LimmyTurn[]>([]);

  readonly hall = signal(true);

  readonly busy = signal(false);

  readonly listening = signal(false);

  readonly error = signal('');

  readonly heard = signal(this.canHear());

  send(): void {
    this.draft.markAsTouched();
    const message = this.draft.value.trim();
    if (!message || this.busy()) {
      return;
    }
    this.ask(message);
  }

  protected listen(): void {
    const Recognizer = speechRecognizer();
    if (!Recognizer) {
      this.error.set('This browser cannot hear you. Type instead.');
      return;
    }
    this.error.set('');
    const ear = new Recognizer();
    ear.lang = 'en-US';
    ear.onresult = (event) => {
      const text = event.results[0]?.[0]?.transcript?.trim() ?? '';
      if (text) {
        this.draft.setValue(text);
        this.ask(text);
      }
    };
    ear.onerror = () => this.error.set('Limmy could not hear that. Type it instead.');
    ear.onend = () => this.listening.set(false);
    this.listening.set(true);
    ear.start();
  }

  protected onHall(event: Event): void {
    this.hall.set((event.target as HTMLInputElement).checked);
  }

  private ask(message: string): void {
    this.error.set('');
    this.busy.set(true);
    this.player.arm();
    this.player.stop();
    const earlier = this.lines().slice(-8);
    this.api.chat(message, earlier).subscribe({
      next: (reply) => {
        this.lines.update((lines) => [...lines, { from: 'you', text: message }, { from: 'limmy', text: reply.reply }]);
        this.draft.setValue('');
        this.busy.set(false);
        this.box()?.nativeElement.focus();
        if (reply.audio && this.hall()) {
          void this.play(reply.audio, true);
        } else if (reply.audio) {
          void this.play(reply.audio, false);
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
    try {
      const bytes = Uint8Array.from(atob(audio), (char) => char.charCodeAt(0));
      await this.player.play(bytes.buffer, hall);
    } catch {
      this.error.set('Limmy answered, but this browser did not play the sound.');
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
