import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, output, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { KnowledgeApi, KnowledgeEntry, KnowledgeInput } from '../../core/api/knowledge-api';
import { fieldErrorsOf, messageOf } from '../../core/auth/session';

/** Extra proof the person adds in their own words: the form, and what they added. */
@Component({
  selector: 'app-evidence-record',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './evidence-record.html',
  styleUrl: './evidence-record.scss',
})
export class EvidenceRecord {
  private readonly api = inject(KnowledgeApi);

  readonly changed = output<void>();

  readonly entries = signal<KnowledgeEntry[]>([]);

  readonly loading = signal(true);

  readonly missing = signal(false);

  readonly saving = signal(false);

  readonly formError = signal('');

  readonly editing = signal<string | null>(null);

  readonly form = new FormGroup({
    sourceType: new FormControl('accomplishment', { nonNullable: true, validators: [Validators.required] }),
    employer: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(160)] }),
    title: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(160)] }),
    startDate: new FormControl('', { nonNullable: true }),
    endDate: new FormControl('', { nonNullable: true }),
    originalText: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(4000)],
    }),
    technologies: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(500)] }),
  });

  constructor() {
    this.reload();
  }

  reload(): void {
    this.api.list().subscribe({
      next: (entries) => {
        this.entries.set(entries);
        this.loading.set(false);
        this.missing.set(false);
      },
      error: (error: unknown) => {
        this.loading.set(false);
        if (error instanceof HttpErrorResponse && error.status === 401) {
          this.missing.set(true);
        } else {
          this.formError.set(messageOf(error));
        }
      },
    });
  }

  edit(entry: KnowledgeEntry): void {
    this.editing.set(entry.id);
    this.formError.set('');
    this.form.setValue({
      sourceType: entry.sourceType,
      employer: entry.employer,
      title: entry.title,
      startDate: entry.startDate ?? '',
      endDate: entry.endDate ?? '',
      originalText: entry.originalText,
      technologies: entry.technologies,
    });
  }

  cancelEdit(): void {
    this.editing.set(null);
    this.form.reset({
      sourceType: 'accomplishment',
      employer: '',
      title: '',
      startDate: '',
      endDate: '',
      originalText: '',
      technologies: '',
    });
  }

  submit(): void {
    this.formError.set('');
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    const value = this.form.getRawValue();
    const body: KnowledgeInput = {
      ...value,
      startDate: value.startDate || null,
      endDate: value.endDate || null,
    };
    const id = this.editing();
    const request = id ? this.api.save(id, body) : this.api.create(body);
    request.subscribe({
      next: () => {
        this.saving.set(false);
        this.cancelEdit();
        this.saved();
      },
      error: (error: unknown) => {
        this.saving.set(false);
        const fieldErrors = fieldErrorsOf(error);
        for (const fieldError of fieldErrors) {
          this.form.get(fieldError.field)?.setErrors({ server: fieldError.message });
        }
        if (fieldErrors.length === 0) {
          this.formError.set(messageOf(error));
        }
      },
    });
  }

  decide(entry: KnowledgeEntry, decision: 'approved' | 'rejected'): void {
    this.formError.set('');
    this.api.decide(entry.id, decision).subscribe({
      next: () => this.saved(),
      error: (error: unknown) => this.formError.set(messageOf(error)),
    });
  }

  remove(entry: KnowledgeEntry): void {
    this.formError.set('');
    this.api.remove(entry.id).subscribe({
      next: () => this.saved(),
      error: (error: unknown) => this.formError.set(messageOf(error)),
    });
  }

  private saved(): void {
    this.reload();
    this.changed.emit();
  }
}
