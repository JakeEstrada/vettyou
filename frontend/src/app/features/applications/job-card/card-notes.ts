import { Component, computed, effect, inject, input, output, signal, untracked } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';

import { ApplicationInput, ApplicationsApi, JobApplication } from '../../../core/api/applications-api';
import { messageOf } from '../../../core/auth/session';

let nextId = 0;

@Component({
  selector: 'app-card-notes',
  imports: [ReactiveFormsModule],
  templateUrl: './card-notes.html',
  styleUrl: './card-notes.scss',
})
export class CardNotes {
  private readonly api = inject(ApplicationsApi);

  readonly item = input.required<JobApplication>();

  readonly readonly = input(false);

  readonly saved = output<JobApplication>();

  readonly saving = signal(false);

  readonly done = signal(false);

  readonly error = signal('');

  readonly form = new FormGroup({
    notes: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(4000)] }),
  });

  protected readonly uid = `card-notes-${++nextId}`;

  private readonly id = computed(() => this.item().id);

  constructor() {
    effect(() => {
      this.id();
      untracked(() => {
        this.form.reset({ notes: this.item().notes });
        this.done.set(false);
        this.error.set('');
      });
    });
  }

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const item = this.item();
    const body: ApplicationInput = {
      title: item.title,
      company: item.company,
      location: item.location,
      pay: item.pay,
      status: item.status,
      postingId: item.postingId,
      appliedAt: item.appliedAt,
      notes: this.form.controls.notes.value.trim(),
      coverLetterId: item.coverLetterId,
    };
    this.error.set('');
    this.done.set(false);
    this.saving.set(true);
    this.api.save(item.id, body).subscribe({
      next: (saved) => {
        this.saving.set(false);
        this.done.set(this.form.controls.notes.value.trim() === body.notes);
        this.saved.emit(saved);
      },
      error: (error: unknown) => {
        this.saving.set(false);
        this.error.set(messageOf(error));
      },
    });
  }
}
