import { HttpErrorResponse } from '@angular/common/http';
import { afterNextRender, Component, computed, ElementRef, inject, Injector, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { filter, map, startWith } from 'rxjs';

import { LimmyApi, LimmyTurn } from '../../../core/api/limmy-api';
import { messageOf, Session } from '../../../core/auth/session';
import { HallPlayer } from '../../../features/limmy/hall-player';
import { answer, GREETING, SUGGESTIONS } from './mascot-answers';

export interface ChatLine {
  readonly from: 'you' | 'helper';
  readonly text: string;
}

const MAX_QUESTION = 300;

@Component({
  selector: 'app-mascot-chat',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './mascot-chat.html',
  styleUrls: ['./mascot-figure.scss', './mascot-chat.scss'],
  host: {
    '(document:keydown.escape)': 'close()',
  },
})
export class MascotChat {
  private readonly injector = inject(Injector);

  private readonly session = inject(Session);

  private readonly api = inject(LimmyApi);

  private readonly player = inject(HallPlayer);

  private readonly router = inject(Router);

  private playToken = 0;

  private readonly mascotButton = viewChild<ElementRef<HTMLButtonElement>>('mascotButton');

  private readonly input = viewChild<ElementRef<HTMLInputElement>>('question');

  private readonly log = viewChild<ElementRef<HTMLElement>>('log');

  /** The full Limmy page already has him; keep the corner helper off that route. */
  readonly hidden = toSignal(
    this.router.events.pipe(
      filter((event): event is NavigationEnd => event instanceof NavigationEnd),
      map(() => this.onLimmyPage()),
      startWith(this.onLimmyPage()),
    ),
    { initialValue: this.onLimmyPage() },
  );

  readonly open = signal(false);

  readonly busy = signal(false);

  readonly speaking = signal(false);

  readonly error = signal('');

  readonly signedIn = computed(() => this.session.account() != null);

  readonly lines = signal<ChatLine[]>([{ from: 'helper', text: GREETING }]);

  readonly suggestions = SUGGESTIONS;

  readonly maxQuestion = MAX_QUESTION;

  readonly form = new FormGroup({
    question: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(MAX_QUESTION)] }),
  });

  constructor() {
    this.router.events
      .pipe(
        filter((event): event is NavigationEnd => event instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe(() => {
        if (this.onLimmyPage()) {
          this.open.set(false);
        }
      });
  }

  toggle(): void {
    if (this.hidden()) {
      return;
    }
    if (this.open()) {
      this.close();
    } else {
      this.open.set(true);
      afterNextRender(() => this.input()?.nativeElement.focus(), { injector: this.injector });
    }
  }

  close(): void {
    if (!this.open()) {
      return;
    }
    this.open.set(false);
    this.mascotButton()?.nativeElement.focus();
  }

  private onLimmyPage(): boolean {
    const path = this.router.url.split(/[?#]/)[0] ?? '';
    return path === '/limmy';
  }

  ask(text?: string): void {
    const question = (text ?? this.form.controls.question.value).trim().slice(0, MAX_QUESTION);
    if (!question || this.busy()) {
      return;
    }
    if (this.signedIn()) {
      this.askLimmy(question);
      return;
    }
    this.lines.update((lines) => [
      ...lines,
      { from: 'you', text: question },
      { from: 'helper', text: answer(question) },
    ]);
    this.form.reset();
    this.follow();
  }

  private askLimmy(question: string): void {
    this.error.set('');
    this.busy.set(true);
    this.speaking.set(false);
    this.player.arm();
    this.player.stop();
    const earlier = this.earlier();
    this.api.chat(question, earlier).subscribe({
      next: (reply) => {
        this.lines.update((lines) => [...lines, { from: 'you', text: question }, { from: 'helper', text: reply.reply }]);
        this.form.reset();
        this.busy.set(false);
        this.follow();
        if (reply.audio) {
          void this.play(reply.audio);
        } else {
          this.error.set('Limmy answered, but his voice did not come back.');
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

  private earlier(): LimmyTurn[] {
    return this.lines()
      .slice(1)
      .slice(-8)
      .map((line) => ({ from: line.from === 'you' ? 'you' : 'limmy', text: line.text }));
  }

  private async play(audio: string): Promise<void> {
    const token = ++this.playToken;
    this.speaking.set(true);
    try {
      const bytes = Uint8Array.from(atob(audio), (char) => char.charCodeAt(0));
      await this.player.play(bytes.buffer, true);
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

  private follow(): void {
    afterNextRender(
      () => {
        const log = this.log()?.nativeElement;
        if (log) {
          log.scrollTop = log.scrollHeight;
        }
        this.input()?.nativeElement.focus();
      },
      { injector: this.injector },
    );
  }
}
