import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Observable, forkJoin, of } from 'rxjs';
import { catchError, map, switchMap } from 'rxjs/operators';

import { ApplicationsApi, JobApplication } from '../../core/api/applications-api';
import { JobPostingApi, JobPostingSummary } from '../../core/api/job-posting-api';
import { TailoredResumeApi, TailoredResumeSummary } from '../../core/api/tailored-resume-api';
import { messageOf } from '../../core/auth/session';
import { ApplicationTracker, TrackableJob } from '../applications/application-tracker';
import { EvidenceRecord } from '../knowledge/evidence-record';
import { MailboxConnect } from '../mail/mailbox-connect';
import { ReviewQueue } from '../review/review-queue';
import { ApplicationDashboard } from './application-dashboard';

/** The signed-in home: what waits on you, how your applications stand, the board, email, and your record. */
@Component({
  selector: 'app-dashboard-page',
  imports: [RouterLink, ApplicationDashboard, ApplicationTracker, MailboxConnect, ReviewQueue, EvidenceRecord],
  templateUrl: './dashboard-page.html',
  styleUrl: './dashboard-page.scss',
})
export class DashboardPage {
  private readonly api = inject(ApplicationsApi);

  private readonly postings = inject(JobPostingApi);

  private readonly resumes = inject(TailoredResumeApi);

  readonly loading = signal(true);

  readonly missing = signal(false);

  readonly error = signal('');

  readonly items = signal<JobApplication[]>([]);

  /** Saved postings not tracked yet, for the table under the board. */
  readonly openings = signal<TrackableJob[]>([]);

  constructor() {
    this.api.list().subscribe({
      next: (items) => {
        this.items.set(items);
        this.loading.set(false);
        this.loadOpenings();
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

  /** A confirmed email can move an application, so read the list again. */
  reload(): void {
    this.api.list().subscribe({
      next: (items) => this.items.set(items),
      error: (error: unknown) => this.error.set(messageOf(error)),
    });
  }

  private loadOpenings(): void {
    this.postings
      .list()
      .pipe(
        switchMap((postings) =>
          postings.length === 0 ? of([] as TrackableJob[]) : forkJoin(postings.map((posting) => this.openingOf(posting))),
        ),
        catchError(() => of([] as TrackableJob[])),
      )
      .subscribe((openings) => this.openings.set(openings));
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
