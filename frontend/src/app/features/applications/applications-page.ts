import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Observable, forkJoin, of } from 'rxjs';
import { catchError, map, switchMap } from 'rxjs/operators';

import { APPLICATION_STATUSES, ApplicationSummary, ApplicationsApi, JobApplication } from '../../core/api/applications-api';
import { JobPostingApi, JobPostingSummary } from '../../core/api/job-posting-api';
import { TailoredResumeApi, TailoredResumeSummary } from '../../core/api/tailored-resume-api';
import { messageOf } from '../../core/auth/session';
import { ApplicationTracker, TrackableJob } from './application-tracker';

@Component({
  selector: 'app-applications-page',
  imports: [RouterLink, ApplicationTracker],
  templateUrl: './applications-page.html',
  styleUrl: './applications-page.scss',
})
export class ApplicationsPage {
  private readonly api = inject(ApplicationsApi);

  private readonly postings = inject(JobPostingApi);

  private readonly resumes = inject(TailoredResumeApi);

  readonly loading = signal(true);

  readonly missing = signal(false);

  readonly error = signal('');

  readonly items = signal<JobApplication[]>([]);

  readonly openings = signal<TrackableJob[]>([]);

  readonly summary = signal<ApplicationSummary | null>(null);

  readonly statuses = APPLICATION_STATUSES;

  constructor() {
    forkJoin({
      items: this.api.list(),
      summary: this.api.summary(),
    })
      .pipe(
        switchMap((loaded) =>
          forkJoin({
            items: of(loaded.items),
            summary: of(loaded.summary),
            postings: this.postings.list().pipe(catchError(() => of([] as JobPostingSummary[]))),
          }),
        ),
        switchMap((library) =>
          forkJoin({
            items: of(library.items),
            summary: of(library.summary),
            openings:
              library.postings.length === 0
                ? of([] as TrackableJob[])
                : forkJoin(library.postings.map((posting) => this.openingOf(posting))),
          }),
        ),
      )
      .subscribe({
        next: (library) => {
          this.items.set(library.items);
          this.summary.set(library.summary);
          this.openings.set(library.openings);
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

  private openingOf(posting: JobPostingSummary): Observable<TrackableJob> {
    const fallback: TrackableJob = {
      postingId: posting.id,
      title: posting.title,
      company: posting.company,
      pay: posting.pay ?? '',
      preview: posting.preview ?? '',
      createdAt: posting.createdAt,
      total: null,
    };
    return this.resumes.list(posting.id).pipe(
      map((list: TailoredResumeSummary[]): TrackableJob => ({ ...fallback, total: list[0]?.total ?? null })),
      catchError(() => of(fallback)),
    );
  }
}
