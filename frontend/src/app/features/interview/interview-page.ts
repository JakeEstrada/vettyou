import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { InterviewApi, InterviewQuestion } from '../../core/api/interview-api';
import { messageOf } from '../../core/auth/session';

@Component({
  selector: 'app-interview-page',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './interview-page.html',
  styleUrl: './interview-page.scss',
})
export class InterviewPage {
  private readonly api = inject(InterviewApi);

  readonly postingId = inject(ActivatedRoute).snapshot.paramMap.get('id') ?? '';

  readonly questions = signal<InterviewQuestion[]>([]);

  readonly loading = signal(true);

  readonly error = signal('');

  readonly saving = signal<string | null>(null);

  readonly drafts = new Map<string, FormGroup<{ setting: FormControl<string>; originalText: FormControl<string> }>>();

  constructor() {
    this.refresh();
  }

  /** A GET receives the CSRF cookie. The POST that opens questions follows only after that. */
  refresh(): void {
    this.loading.set(true);
    this.error.set('');
    this.api.list(this.postingId).subscribe({
      next: () => this.open(),
      error: (error: unknown) => {
        this.loading.set(false);
        this.error.set(this.problem(error));
      },
    });
  }

  open(): void {
    this.loading.set(true);
    this.error.set('');
    this.api.open(this.postingId).subscribe({
      next: (questions) => {
        this.questions.set(questions);
        for (const question of questions) {
          if (question.status === 'open' && !this.drafts.has(question.id)) {
            this.drafts.set(question.id, this.form());
          }
        }
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.loading.set(false);
        this.error.set(this.problem(error));
      },
    });
  }

  draft(id: string): FormGroup<{ setting: FormControl<string>; originalText: FormControl<string> }> {
    return this.drafts.get(id) ?? this.form();
  }

  answer(question: InterviewQuestion): void {
    const form = this.drafts.get(question.id);
    if (!form || form.invalid) {
      form?.markAllAsTouched();
      return;
    }
    this.saving.set(question.id);
    this.error.set('');
    const value = form.controls.setting.value;
    const setting = value === 'academic' || value === 'personal' || value === 'theoretical' ? value : 'professional';
    this.api
      .answer(this.postingId, question.id, {
        setting,
        originalText: form.controls.originalText.value,
      })
      .subscribe({
        next: (saved) => {
          this.questions.update((rows) => rows.map((row) => (row.id === saved.id ? saved : row)));
          this.saving.set(null);
        },
        error: (error: unknown) => {
          this.saving.set(null);
          this.error.set(messageOf(error));
        },
      });
  }

  dismiss(question: InterviewQuestion): void {
    this.saving.set(question.id);
    this.error.set('');
    this.api.dismiss(this.postingId, question.id).subscribe({
      next: (saved) => {
        this.questions.update((rows) => rows.map((row) => (row.id === saved.id ? saved : row)));
        this.saving.set(null);
      },
      error: (error: unknown) => {
        this.saving.set(null);
        this.error.set(messageOf(error));
      },
    });
  }

  private form(): FormGroup<{ setting: FormControl<string>; originalText: FormControl<string> }> {
    return new FormGroup({
      setting: new FormControl('professional', { nonNullable: true, validators: [Validators.required] }),
      originalText: new FormControl('', {
        nonNullable: true,
        validators: [Validators.required, Validators.maxLength(4000)],
      }),
    });
  }

  private problem(error: unknown): string {
    if (error instanceof HttpErrorResponse && error.status === 404) {
      return 'This posting is not on this account.';
    }
    return messageOf(error);
  }
}
