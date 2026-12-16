import { Component, computed, effect, inject, input, model, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { ApplicationInput, ApplicationsApi, JobApplication } from '../../core/api/applications-api';
import { jobsFromHistory } from '../../core/api/history-file';
import { JobPosting, JobPostingApi } from '../../core/api/job-posting-api';
import { messageOf } from '../../core/auth/session';
import { day } from '../../shared/format/dates';
import { postingBlocks } from '../../shared/format/posting';
import { BOARD, labelOf } from './application-status';
import { JobCardDialog } from './job-card/job-card-dialog';

const SHOWN = 3;

/** These columns stay on the board so an empty account still matches the sample layout. */
const ALWAYS = ['sent', 'forward', 'rejected'];

export interface TrackableJob {
  postingId: string;
  title: string;
  company: string;
  pay: string;
  preview: string;
  createdAt: string;
  total: number | null;
}

export interface LedgerRow {
  key: string;
  application: JobApplication | null;
  postingId: string | null;
  title: string;
  company: string;
  pay: string;
  preview: string;
  estimate: number | null;
  date: string;
  status: JobApplication['status'] | null;
}

@Component({
  selector: 'app-application-tracker',
  imports: [RouterLink, JobCardDialog],
  templateUrl: './application-tracker.html',
  styleUrl: './application-tracker.scss',
})
export class ApplicationTracker {
  private readonly api = inject(ApplicationsApi);

  private readonly postings = inject(JobPostingApi);

  private readonly router = inject(Router);

  private readonly route = inject(ActivatedRoute);

  /** Two-way, so the charts beside the board see a delete, a new track, or a card save. */
  readonly items = model<JobApplication[]>([]);

  readonly openings = input<TrackableJob[]>([]);

  readonly error = signal('');

  readonly confirming = signal('');

  readonly tracking = signal('');

  readonly looking = signal('');

  readonly importing = signal(false);

  readonly importNote = signal('');

  readonly opened = signal('');

  readonly details = signal<Record<string, JobPosting>>({});

  readonly rows = computed(() => this.ledger());

  readonly tracked = computed(() => this.rows().filter((row) => row.application));

  readonly loose = computed(() => this.rows().filter((row) => !row.application));

  /** Columns that are opened past the first few tickets. */
  readonly expanded = signal<string[]>([]);

  /** Sent work first, like the landing sample. Applications, Moving forward, and Rejections stay even when empty. Newest tickets on top. */
  readonly columns = computed(() => {
    const tracked = this.tracked();
    const open = this.expanded();
    return [...BOARD]
      .sort((a, b) => Number(a.id === 'draft') - Number(b.id === 'draft'))
      .map((column) => {
        const items = tracked.filter((row) => row.status !== null && column.statuses.includes(row.status));
        const isOpen = open.includes(column.id);
        return {
          ...column,
          items,
          open: isOpen,
          shown: isOpen ? items : items.slice(0, SHOWN),
          more: Math.max(0, items.length - SHOWN),
        };
      })
      .filter((column) => column.items.length > 0 || ALWAYS.includes(column.id));
  });

  /** The application whose card is open; kept in the `card` query parameter. */
  readonly card = signal('');

  readonly cardItem = computed(() => this.shown().find((item) => item.id === this.card()) ?? null);

  constructor() {
    this.route.queryParamMap.pipe(takeUntilDestroyed()).subscribe((params) => this.card.set(params.get('card') ?? ''));
    effect(() => {
      for (const row of this.rows()) {
        if (row.postingId && this.scoreOf(row) === null && !this.details()[row.postingId]) {
          this.load(row.postingId);
        }
      }
    });
  }

  shown(): JobApplication[] {
    return [...this.items()].sort((a, b) => dateOf(b).localeCompare(dateOf(a)));
  }

  when(iso: string): string {
    return day(iso);
  }

  statusOf(item: JobApplication): string {
    return labelOf(item.status);
  }

  toggleColumn(id: string): void {
    this.expanded.update((open) => (open.includes(id) ? open.filter((item) => item !== id) : [...open, id]));
  }

  openCard(item: JobApplication): void {
    this.card.set(item.id);
    this.remember(item.id);
  }

  closeCard(): void {
    this.card.set('');
    this.remember(null);
  }

  cardChanged(saved: JobApplication): void {
    this.items.set(this.shown().map((existing) => (existing.id === saved.id ? saved : existing)));
  }

  scoreOf(row: LedgerRow): number | null {
    if (row.application?.snappedAt) {
      return row.estimate;
    }
    return this.detail(row.postingId)?.score.total ?? row.estimate;
  }

  detail(postingId: string | null): JobPosting | null {
    return postingId ? (this.details()[postingId] ?? null) : null;
  }

  blocks(body: string): ReturnType<typeof postingBlocks> {
    return postingBlocks(body);
  }

  openPosting(row: LedgerRow): void {
    if (!row.postingId) {
      return;
    }
    if (this.opened() === row.key) {
      this.opened.set('');
      return;
    }
    this.opened.set(row.key);
    this.load(row.postingId);
  }

  async importFile(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) {
      return;
    }
    this.error.set('');
    this.importNote.set('');
    this.importing.set(true);
    let jobs;
    try {
      jobs = jobsFromHistory(JSON.parse(await file.text()) as unknown);
    } catch {
      this.importing.set(false);
      this.error.set('That file is not a job history JSON.');
      return;
    }
    this.api.importHistory(jobs).subscribe({
      next: (result) => {
        this.importing.set(false);
        this.items.set([...result.applications, ...this.shown()]);
        this.importNote.set(noteOf(result.imported, result.skipped));
      },
      error: (error: unknown) => {
        this.importing.set(false);
        this.error.set(messageOf(error));
      },
    });
  }

  track(job: TrackableJob): void {
    this.error.set('');
    this.tracking.set(job.postingId);
    this.api.create(this.body(job.title, job.company, job.pay, 'draft', '', job.postingId)).subscribe({
      next: (created) => {
        this.tracking.set('');
        this.items.set([{ ...created, estimate: created.estimate ?? job.total }, ...this.shown()]);
      },
      error: (error: unknown) => {
        this.tracking.set('');
        this.error.set(messageOf(error));
      },
    });
  }

  remove(id: string): void {
    this.error.set('');
    this.api.remove(id).subscribe({
      next: () => {
        this.confirming.set('');
        this.items.set(this.shown().filter((item) => item.id !== id));
      },
      error: (error: unknown) => this.error.set(messageOf(error)),
    });
  }

  private remember(card: string | null): void {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { card },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }

  private load(postingId: string): void {
    if (this.details()[postingId]) {
      return;
    }
    this.looking.set(postingId);
    this.postings.get(postingId).subscribe({
      next: (posting) => {
        this.details.update((map) => ({ ...map, [postingId]: posting }));
        if (this.looking() === postingId) {
          this.looking.set('');
        }
      },
      error: (error: unknown) => {
        if (this.looking() === postingId) {
          this.looking.set('');
        }
        this.error.set(messageOf(error));
      },
    });
  }

  private ledger(): LedgerRow[] {
    const apps = this.shown();
    const byPosting = new Map(this.openings().map((job) => [job.postingId, job]));
    const rows: LedgerRow[] = apps.map((item) => {
      const job = item.postingId ? byPosting.get(item.postingId) : undefined;
      return {
        key: item.id,
        application: item,
        postingId: item.postingId,
        title: named(item.title, job?.title),
        company: item.company || job?.company || '',
        pay: item.pay || job?.pay || '',
        preview: job?.preview || '',
        estimate: item.snappedAt ? item.estimate : (item.estimate ?? job?.total ?? null),
        date: dateOf(item),
        status: item.status,
      };
    });
    for (const job of this.openings()) {
      if (isTracked(apps, job)) {
        continue;
      }
      rows.push({
        key: job.postingId,
        application: null,
        postingId: job.postingId,
        title: named(job.title, ''),
        company: job.company,
        pay: job.pay,
        preview: job.preview,
        estimate: job.total,
        date: job.createdAt,
        status: null,
      });
    }
    return rows.sort((a, b) => b.date.localeCompare(a.date));
  }

  private body(
    title: string,
    company: string,
    pay: string,
    status: JobApplication['status'],
    notes: string,
    postingId: string | null,
  ): ApplicationInput {
    return {
      title: title.trim(),
      company: company.trim(),
      location: '',
      pay: (pay ?? '').trim(),
      status,
      postingId,
      appliedAt: status === 'applied' ? new Date().toISOString() : null,
      notes: notes.trim(),
    };
  }
}

function named(title: string, fallback: string | undefined): string {
  const value = title.trim();
  if (value !== '' && value.toLowerCase() !== 'untitled posting') {
    return value;
  }
  const next = (fallback ?? '').trim();
  return next !== '' && next.toLowerCase() !== 'untitled posting' ? next : value;
}

function dateOf(item: JobApplication): string {
  return item.appliedAt || item.createdAt;
}

function noteOf(imported: number, skipped: number): string {
  const saved = imported === 1 ? 'Imported 1 job.' : `Imported ${imported} jobs.`;
  if (skipped === 0) {
    return saved;
  }
  return `${saved} Skipped ${skipped} with no recoverable title, already saved, or reference only.`;
}

function isTracked(apps: JobApplication[], job: TrackableJob): boolean {
  return apps.some(
    (item) =>
      item.postingId === job.postingId ||
      (item.title === job.title && item.company === job.company),
  );
}
