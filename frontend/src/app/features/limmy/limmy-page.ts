import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, effect, ElementRef, inject, OnDestroy, signal, viewChild } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';

import {
  LimmyApi,
  LimmyProject,
  LimmyThreadSummary,
  LimmyTurn,
} from '../../core/api/limmy-api';
import { Session, messageOf } from '../../core/auth/session';
import { HallPlayer } from './hall-player';
import { LimmyFigure, LimmyMood } from './limmy-figure';

interface FloatLine {
  id: number;
  from: 'you' | 'limmy';
  text: string;
  fading: boolean;
}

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
export class LimmyPage implements OnDestroy {
  protected readonly session = inject(Session);

  private readonly api = inject(LimmyApi);

  private readonly player = inject(HallPlayer);

  private readonly box = viewChild<ElementRef<HTMLTextAreaElement>>('box');

  private ear: SpeechRecognizer | null = null;

  private capture = '';

  private deliver = false;

  private playToken = 0;

  private floatId = 0;

  private fadeTimer: ReturnType<typeof setTimeout> | null = null;

  private clearTimer: ReturnType<typeof setTimeout> | null = null;

  private bootstrapped = false;

  readonly draft = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(1000)] });

  readonly projectName = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.maxLength(80)],
  });

  readonly lines = signal<LimmyTurn[]>([]);

  readonly floats = signal<FloatLine[]>([]);

  readonly historyOpen = signal(false);

  readonly projects = signal<LimmyProject[]>([]);

  readonly threads = signal<LimmyThreadSummary[]>([]);

  readonly selectedProjectId = signal<string | null>(null);

  readonly activeThreadId = signal<string | null>(null);

  readonly makingProject = signal(false);

  readonly loading = signal(false);

  readonly hall = signal(true);

  readonly busy = signal(false);

  readonly listening = signal(false);

  readonly speaking = signal(false);

  readonly error = signal('');

  readonly heard = signal(this.canHear());

  readonly visibleThreads = computed(() => {
    const projectId = this.selectedProjectId();
    const threads = this.threads();
    if (projectId === null) {
      return threads;
    }
    return threads.filter((thread) => thread.projectId === projectId);
  });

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

  constructor() {
    effect(() => {
      const account = this.session.account();
      if (!account) {
        this.bootstrapped = false;
        this.projects.set([]);
        this.threads.set([]);
        this.activeThreadId.set(null);
        this.lines.set([]);
        this.floats.set([]);
        this.historyOpen.set(false);
        this.clearFloatTimers();
        return;
      }
      if (!this.bootstrapped) {
        this.bootstrapped = true;
        this.refreshShelf();
      }
    });
  }

  ngOnDestroy(): void {
    this.clearFloatTimers();
  }

  toggleHistory(): void {
    this.historyOpen.update((open) => !open);
    if (this.historyOpen()) {
      this.floats.set([]);
      this.clearFloatTimers();
    }
  }

  closeHistory(): void {
    this.historyOpen.set(false);
  }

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

  selectProject(projectId: string | null): void {
    this.selectedProjectId.set(projectId);
  }

  startProject(): void {
    this.makingProject.set(true);
    this.projectName.setValue('');
  }

  cancelProject(): void {
    this.makingProject.set(false);
    this.projectName.reset('');
  }

  createProject(): void {
    this.projectName.markAsTouched();
    const name = this.projectName.value.trim();
    if (!name || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.api.createProject(name).subscribe({
      next: (project) => {
        this.projects.update((list) => [project, ...list]);
        this.selectedProjectId.set(project.id);
        this.makingProject.set(false);
        this.projectName.reset('');
        this.busy.set(false);
        this.newChat();
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  newChat(): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.api.createThread(this.selectedProjectId(), 'New chat').subscribe({
      next: (thread) => {
        this.threads.update((list) => [thread, ...list]);
        this.activeThreadId.set(thread.id);
        this.lines.set([]);
        this.floats.set([]);
        this.historyOpen.set(false);
        this.clearFloatTimers();
        this.busy.set(false);
        this.box()?.nativeElement.focus();
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  openThread(threadId: string): void {
    if (this.busy()) {
      return;
    }
    if (this.activeThreadId() === threadId) {
      this.historyOpen.set(true);
      this.floats.set([]);
      this.clearFloatTimers();
      return;
    }
    this.loading.set(true);
    this.error.set('');
    this.api.getThread(threadId).subscribe({
      next: (thread) => {
        this.activeThreadId.set(thread.id);
        this.lines.set(thread.messages.map((message) => ({ from: message.from, text: message.text })));
        this.floats.set([]);
        this.clearFloatTimers();
        this.historyOpen.set(thread.messages.length > 0);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.loading.set(false);
        this.fail(error);
      },
    });
  }

  removeThread(threadId: string, event: Event): void {
    event.stopPropagation();
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.api.deleteThread(threadId).subscribe({
      next: () => {
        this.threads.update((list) => list.filter((thread) => thread.id !== threadId));
        if (this.activeThreadId() === threadId) {
          this.activeThreadId.set(null);
          this.lines.set([]);
          this.floats.set([]);
          this.historyOpen.set(false);
          this.clearFloatTimers();
        }
        this.busy.set(false);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  private refreshShelf(): void {
    this.loading.set(true);
    this.error.set('');
    forkJoin({
      projects: this.api.listProjects(),
      threads: this.api.listThreads(),
    }).subscribe({
      next: ({ projects, threads }) => {
        this.projects.set(projects);
        this.threads.set(threads);
        this.loading.set(false);
        if (threads.length > 0) {
          this.activeThreadId.set(threads[0].id);
          this.api.getThread(threads[0].id).subscribe({
            next: (thread) => {
              this.lines.set(thread.messages.map((message) => ({ from: message.from, text: message.text })));
            },
            error: (error: unknown) => this.fail(error),
          });
        }
      },
      error: (error: unknown) => {
        this.loading.set(false);
        this.fail(error);
      },
    });
  }

  private ask(message: string): void {
    this.deliver = false;
    this.error.set('');
    this.busy.set(true);
    this.speaking.set(false);
    this.historyOpen.set(false);
    this.showFloat('you', message);
    this.player.arm();
    this.player.stop();
    const activeId = this.activeThreadId();
    if (activeId) {
      this.postTurn(message, activeId);
      return;
    }
    this.api.createThread(this.selectedProjectId(), 'New chat').subscribe({
      next: (thread) => {
        this.threads.update((list) => [thread, ...list]);
        this.activeThreadId.set(thread.id);
        this.postTurn(message, thread.id);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  private postTurn(message: string, threadId: string): void {
    const earlier = this.lines().slice(-8);
    this.api.chat(message, earlier, threadId).subscribe({
      next: (reply) => {
        this.lines.update((lines) => [...lines, { from: 'you', text: message }, { from: 'limmy', text: reply.reply }]);
        this.threads.update((list) =>
          list.map((item) =>
            item.id === threadId && item.title === 'New chat' ? { ...item, title: titleFrom(message) } : item,
          ),
        );
        this.showFloat('limmy', reply.reply);
        this.draft.setValue('');
        this.busy.set(false);
        this.box()?.nativeElement.focus();
        if (reply.audio) {
          void this.play(reply.audio, this.hall());
        } else {
          this.error.set('Limmy answered in the chat, but his voice did not come back.');
          this.scheduleFloatFade(4500);
        }
      },
      error: (error: unknown) => this.fail(error),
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
        this.scheduleFloatFade(2200);
      }
    }
  }

  private showFloat(from: 'you' | 'limmy', text: string): void {
    this.clearFloatTimers();
    this.floats.update((list) => {
      const next = [...list.filter((line) => !line.fading), { id: ++this.floatId, from, text, fading: false }];
      return next.slice(-4);
    });
  }

  private scheduleFloatFade(holdMs: number): void {
    this.clearFloatTimers();
    this.fadeTimer = setTimeout(() => {
      this.floats.update((list) => list.map((line) => ({ ...line, fading: true })));
      this.clearTimer = setTimeout(() => this.floats.set([]), 1200);
    }, holdMs);
  }

  private clearFloatTimers(): void {
    if (this.fadeTimer) {
      clearTimeout(this.fadeTimer);
      this.fadeTimer = null;
    }
    if (this.clearTimer) {
      clearTimeout(this.clearTimer);
      this.clearTimer = null;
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

  private fail(error: unknown): void {
    this.busy.set(false);
    if (error instanceof HttpErrorResponse && error.status === 401) {
      this.session.clear();
    }
    this.error.set(messageOf(error));
  }

  private canHear(): boolean {
    return speechRecognizer() !== null;
  }
}

function titleFrom(message: string): string {
  const text = message.trim();
  if (text.length <= 60) {
    return text;
  }
  return `${text.slice(0, 57).trim()}…`;
}

function speechRecognizer(): (new () => SpeechRecognizer) | null {
  const browser = window as Window & {
    SpeechRecognition?: new () => SpeechRecognizer;
    webkitSpeechRecognition?: new () => SpeechRecognizer;
  };
  return browser.SpeechRecognition ?? browser.webkitSpeechRecognition ?? null;
}
