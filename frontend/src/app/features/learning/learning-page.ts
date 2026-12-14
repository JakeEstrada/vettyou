import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { LearningApi, LearningGap, LearningStatus } from '../../core/api/learning-api';
import { messageOf } from '../../core/auth/session';

@Component({
  selector: 'app-learning-page',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './learning-page.html',
  styleUrl: './learning-page.scss',
})
export class LearningPage {
  private readonly api = inject(LearningApi);

  readonly loading = signal(true);

  readonly missing = signal(false);

  readonly error = signal('');

  readonly note = signal('');

  readonly gaps = signal<LearningGap[]>([]);

  readonly saving = signal('');

  private readonly drafts = new Map<string, FormGroup<{ status: FormControl<string> }>>();

  constructor() {
    this.api.board().subscribe({
      next: (board) => {
        this.note.set(board.note);
        this.gaps.set(board.gaps);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.loading.set(false);
        if (error instanceof HttpErrorResponse && error.status === 401) {
          this.missing.set(true);
        } else {
          this.error.set(messageOf(error));
        }
      },
    });
  }

  key(gap: LearningGap): string {
    return `${gap.skill}|${gap.importance}`;
  }

  draft(gap: LearningGap): FormGroup<{ status: FormControl<string> }> {
    const existing = this.drafts.get(this.key(gap));
    if (existing) {
      return existing;
    }
    const form = new FormGroup({
      status: new FormControl(gap.mark ?? '', { nonNullable: true, validators: [Validators.required] }),
    });
    this.drafts.set(this.key(gap), form);
    return form;
  }

  label(gap: LearningGap): string {
    return gap.importance === 'required' ? 'Required' : 'Preferred';
  }

  save(gap: LearningGap): void {
    const status = this.draft(gap).controls.status.value;
    if (!this.draft(gap).valid || this.saving()) {
      return;
    }
    this.saving.set(this.key(gap));
    this.error.set('');
    this.api.mark(gap.skill, gap.importance, status as LearningStatus).subscribe({
      next: (saved) => {
        this.gaps.update((rows) => rows.map((row) => (this.key(row) === this.key(gap) ? saved : row)));
        this.saving.set('');
      },
      error: (error: unknown) => {
        this.saving.set('');
        this.error.set(messageOf(error));
      },
    });
  }
}
