import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { JobPostingApi, JobPostingSummary } from '../../core/api/job-posting-api';
import { PackageMode } from '../../core/api/application-package-api';
import { fieldErrorsOf, messageOf } from '../../core/auth/session';

const MAX_POSTING_CHARS = 60_000;

@Component({
  selector: 'app-jobs-page',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './jobs-page.html',
  styleUrl: './jobs-page.scss',
})
export class JobsPage {
  private readonly api = inject(JobPostingApi);

  private readonly router = inject(Router);

  readonly postings = signal<JobPostingSummary[]>([]);

  readonly loading = signal(true);

  readonly missing = signal(false);

  readonly sending = signal(false);

  readonly formError = signal('');

  readonly confirming = signal('');

  readonly deleting = signal(false);

  readonly form = new FormGroup({
    url: new FormControl('', { nonNullable: true }),
    body: new FormControl('', {
      nonNullable: true,
      validators: [Validators.maxLength(MAX_POSTING_CHARS)],
    }),
    mode: new FormControl<PackageMode>('standard', { nonNullable: true }),
  });

  readonly sourceUrl = signal('');

  constructor() {
    this.api.list().subscribe({
      next: (postings) => {
        this.postings.set(postings);
        this.loading.set(false);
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

  submit(): void {
    this.formError.set('');
    const body = this.form.controls.body.value.trim();
    const url = this.form.controls.url.value.trim();
    if (body === '' && url === '') {
      this.form.markAllAsTouched();
      this.formError.set('Paste a job posting or enter its URL.');
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.sending.set(true);
    if (body !== '') {
      this.api.create(body, this.sourceUrl() || url).subscribe({
        next: (posting) => this.open(posting.id),
        error: (error: unknown) => this.fail(error),
      });
      return;
    }
    this.api.fromUrl(url).subscribe({
      next: (result) => {
        if (result.outcome === 'paste_required' || !result.posting) {
          this.sending.set(false);
          this.sourceUrl.set(result.canonicalUrl);
          this.formError.set(result.message);
          return;
        }
        this.open(result.posting.id);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  private open(id: string): void {
    const mode = this.form.controls.mode.value;
    void this.router.navigate(['/jobs', id, 'package'], mode === 'ai' ? { queryParams: { mode } } : {});
  }

  private fail(error: unknown): void {
    this.sending.set(false);
    const fieldErrors = fieldErrorsOf(error);
    this.formError.set(fieldErrors.length > 0 ? fieldErrors[0].message : messageOf(error));
  }

  remove(id: string): void {
    this.deleting.set(true);
    this.formError.set('');
    this.api.remove(id).subscribe({
      next: () => {
        this.deleting.set(false);
        this.confirming.set('');
        this.postings.update((postings) => postings.filter((posting) => posting.id !== id));
      },
      error: (error: unknown) => {
        this.deleting.set(false);
        this.formError.set(messageOf(error));
      },
    });
  }
}
