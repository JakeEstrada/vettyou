import { afterNextRender, Component, ElementRef, inject, Injector, signal, viewChild } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';

import { answer, GREETING, SUGGESTIONS } from './mascot-answers';

export interface ChatLine {
  readonly from: 'you' | 'helper';
  readonly text: string;
}

const MAX_QUESTION = 300;

@Component({
  selector: 'app-mascot-chat',
  imports: [ReactiveFormsModule],
  templateUrl: './mascot-chat.html',
  styleUrls: ['./mascot-figure.scss', './mascot-chat.scss'],
  host: {
    '(document:keydown.escape)': 'close()',
  },
})
export class MascotChat {
  private readonly injector = inject(Injector);

  private readonly mascotButton = viewChild.required<ElementRef<HTMLButtonElement>>('mascotButton');

  private readonly input = viewChild<ElementRef<HTMLInputElement>>('question');

  private readonly log = viewChild<ElementRef<HTMLElement>>('log');

  readonly open = signal(false);

  readonly lines = signal<ChatLine[]>([{ from: 'helper', text: GREETING }]);

  readonly suggestions = SUGGESTIONS;

  readonly maxQuestion = MAX_QUESTION;

  readonly form = new FormGroup({
    question: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(MAX_QUESTION)] }),
  });

  toggle(): void {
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
    this.mascotButton().nativeElement.focus();
  }

  ask(text?: string): void {
    const question = (text ?? this.form.controls.question.value).trim().slice(0, MAX_QUESTION);
    if (!question) {
      return;
    }
    this.lines.update((lines) => [
      ...lines,
      { from: 'you', text: question },
      { from: 'helper', text: answer(question) },
    ]);
    this.form.reset();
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
