import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Observable, timer } from 'rxjs';
import { filter, first, switchMap, takeWhile } from 'rxjs/operators';

import {
  ApplicationPackage,
  ApplicationPackageApi,
  PackageMeasure,
  PackageMode,
} from '../../core/api/application-package-api';
import { JobPostingApi } from '../../core/api/job-posting-api';
import { TailorApi, TailorRun } from '../../core/api/tailor-api';
import { ResumeEvidence, TailoredResumeApi } from '../../core/api/tailored-resume-api';
import { messageOf } from '../../core/auth/session';

const POSTING_BUSY = ['reading', 'matching'];

const RUN_BUSY = ['analyzing', 'writing', 'reviewing'];

const POLL_MS = 1500;

@Component({
  selector: 'app-package-page',
  imports: [RouterLink, DatePipe, ReactiveFormsModule],
  templateUrl: './package-page.html',
  styleUrl: './package-page.scss',
})
export class PackagePage {
  private readonly packages = inject(ApplicationPackageApi);

  private readonly jobs = inject(JobPostingApi);

  private readonly resumes = inject(TailoredResumeApi);

  private readonly tailor = inject(TailorApi);

  private readonly router = inject(Router);

  private readonly destroyRef = inject(DestroyRef);

  private readonly route = inject(ActivatedRoute).snapshot;

  readonly postingId = this.route.paramMap.get('id') ?? '';

  readonly pkg = signal<ApplicationPackage | null>(null);

  readonly run = signal<TailorRun | null>(null);

  readonly evidence = signal<ResumeEvidence | null>(null);

  readonly loading = signal(true);

  readonly missing = signal(false);

  readonly error = signal('');

  /** The action in progress, so its button can say so and the others wait. */
  readonly working = signal('');

  readonly mode = new FormControl<PackageMode>(this.route.queryParamMap.get('mode') === 'ai' ? 'ai' : 'standard', {
    nonNullable: true,
  });

  /** True only when the person picked AI-enhanced on the jobs page for this posting just now. */
  private autoAi = this.route.queryParamMap.get('mode') === 'ai';

  /** Set when the person chose AI-enhanced up front, so the drafts are written once the match finishes. */
  private autoWrite = false;

  private firstLoad = true;

  private busySince = 0;

  readonly waitingLong = signal(false);

  readonly busy = computed(() => {
    const pkg = this.pkg();
    return pkg != null && POSTING_BUSY.includes(pkg.status);
  });

  readonly runBusy = computed(() => {
    const run = this.run();
    return run != null && RUN_BUSY.includes(run.status);
  });

  readonly selectedVersion = computed(() => {
    const pkg = this.pkg();
    return pkg?.versions.find((version) => version.id === pkg.selectedResumeId) ?? null;
  });

  readonly sentVersion = computed(() => this.pkg()?.versions.find((version) => version.sent) ?? null);

  readonly zip = computed(() => this.pkg()?.documents.find((doc) => doc.file.endsWith('(ZIP)')) ?? null);

  readonly files = computed(() => this.pkg()?.documents.filter((doc) => !doc.file.endsWith('(ZIP)')) ?? []);

  constructor() {
    this.load(this.route.queryParamMap.get('resume') ?? '');
    this.mode.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((mode) => {
      if (mode === 'ai' && this.run() == null) {
        this.loadRun();
      }
    });
  }

  load(resumeId = ''): void {
    this.error.set('');
    this.packages.get(this.postingId, resumeId).subscribe({
      next: (pkg) => this.show(pkg),
      error: (error: unknown) => this.fail(error),
    });
  }

  selectVersion(id: string): void {
    this.evidence.set(null);
    this.load(id);
  }

  /** Checks the posting against the current record, then builds a new version. Earlier versions stay as they are. */
  rematch(): void {
    this.working.set('rematch');
    this.error.set('');
    this.jobs
      .rematch(this.postingId)
      .pipe(
        switchMap(() => this.untilSettled()),
        switchMap((pkg) => {
          if (pkg.status !== 'ready') {
            throw new Error(pkg.error || 'The posting could not be checked again.');
          }
          return this.resumes.build(this.postingId);
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (resume) => {
          this.working.set('');
          this.evidence.set(null);
          this.load(resume.id);
        },
        error: (error: unknown) => this.fail(error),
      });
  }

  build(): void {
    this.working.set('build');
    this.error.set('');
    this.resumes.build(this.postingId).subscribe({
      next: (resume) => {
        this.working.set('');
        this.load(resume.id);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  stopRead(): void {
    this.working.set('stop-read');
    this.error.set('');
    this.jobs.cancelRead(this.postingId).subscribe({
      next: () => {
        this.working.set('');
        this.busySince = 0;
        this.waitingLong.set(false);
        this.load();
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  retryRead(): void {
    this.working.set('retry-read');
    this.error.set('');
    this.firstLoad = true;
    this.busySince = 0;
    this.waitingLong.set(false);
    this.jobs
      .reread(this.postingId)
      .pipe(
        switchMap(() => this.untilSettled()),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (pkg) => {
          this.working.set('');
          this.show(pkg);
        },
        error: (error: unknown) => this.fail(error),
      });
  }

  startAi(): void {
    this.working.set('ai');
    this.error.set('');
    this.tailor.start(this.postingId).subscribe({
      next: (run) => {
        this.working.set('');
        this.watch(run.id);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  write(): void {
    const run = this.run();
    if (!run) {
      return;
    }
    this.working.set('write');
    this.error.set('');
    this.tailor.write(run.id).subscribe({
      next: (next) => {
        this.working.set('');
        this.watch(next.id);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  cancelAi(): void {
    const run = this.run();
    if (!run) {
      return;
    }
    this.working.set('cancel');
    this.tailor.cancel(run.id).subscribe({
      next: (next) => {
        this.working.set('');
        this.run.set(next);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  retryAi(): void {
    const run = this.run();
    if (!run) {
      return;
    }
    this.working.set('retry');
    this.error.set('');
    this.tailor.retry(run.id).subscribe({
      next: (next) => {
        this.working.set('');
        this.watch(next.id);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  /** Java checks the draft against the saved lines again, renders it, and saves it as a new version. */
  print(draftVersion: number): void {
    const run = this.run();
    if (!run) {
      return;
    }
    this.working.set('print-' + draftVersion);
    this.error.set('');
    this.resumes.printDraft(run.id, draftVersion).subscribe({
      next: (resume) => {
        this.working.set('');
        this.evidence.set(null);
        this.load(resume.id);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  toggleEvidence(): void {
    if (this.evidence()) {
      this.evidence.set(null);
      return;
    }
    const id = this.pkg()?.selectedResumeId;
    if (!id) {
      return;
    }
    this.working.set('evidence');
    this.resumes.evidence(this.postingId, id).subscribe({
      next: (evidence) => {
        this.working.set('');
        this.evidence.set(evidence);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  printed(draftVersion: number): boolean {
    return this.pkg()?.aiRun?.printed.includes(draftVersion) ?? false;
  }

  measureNumber(measure: PackageMeasure | null): string {
    return measure?.total == null ? 'Not scored yet' : String(measure.total);
  }

  dollars(micros: number | null | undefined): string {
    return micros == null ? 'not priced' : `$${(micros / 1_000_000).toFixed(4)}`;
  }

  seconds(ms: number): string {
    return `${(ms / 1000).toFixed(1)} s`;
  }

  statusLabel(status: string): string {
    switch (status) {
      case 'not_shown':
        return 'Not shown by your record';
      case 'changed':
        return 'A line this relied on changed';
      case 'gap':
        return "You said you don't have this";
      case 'unclear':
        return 'Needs your answer';
      default:
        return status;
    }
  }

  private show(pkg: ApplicationPackage): void {
    this.pkg.set(pkg);
    this.loading.set(false);
    if (POSTING_BUSY.includes(pkg.status)) {
      if (this.busySince === 0) {
        this.busySince = Date.now();
      }
      this.waitingLong.set(Date.now() - this.busySince >= 45_000);
    } else {
      this.busySince = 0;
      this.waitingLong.set(false);
    }
    if (POSTING_BUSY.includes(pkg.status) || (pkg.status === 'ready' && pkg.versions.length === 0 && this.firstLoad)) {
      this.firstLoad = false;
      this.untilSettled()
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({ next: (settled) => this.show(settled), error: (error: unknown) => this.fail(error) });
      return;
    }
    if (pkg.aiRun && this.run() == null) {
      this.mode.setValue('ai', { emitEvent: false });
      this.watch(pkg.aiRun.id);
    } else if (this.autoAi && pkg.status === 'ready') {
      this.autoAi = false;
      void this.router.navigate([], { queryParams: { mode: null }, queryParamsHandling: 'merge', replaceUrl: true });
      if (pkg.aiAvailable && pkg.aiRun == null) {
        this.autoWrite = true;
        this.startAi();
      }
    }
  }

  /** Polls the package until the posting is no longer being read or matched and the first version exists. */
  private untilSettled(): Observable<ApplicationPackage> {
    let tries = 0;
    return timer(POLL_MS, POLL_MS).pipe(
      switchMap(() => this.packages.get(this.postingId)),
      filter((pkg) => {
        tries++;
        const settled = !POSTING_BUSY.includes(pkg.status) && (pkg.status !== 'ready' || pkg.versions.length > 0);
        if (!settled) {
          this.pkg.set(pkg);
        }
        return settled || tries >= 40;
      }),
      first(),
    );
  }

  private loadRun(): void {
    this.tailor.latest(this.postingId).subscribe({
      next: (run) => {
        if (run) {
          this.watch(run.id);
        }
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  private watch(id: string): void {
    timer(0, POLL_MS)
      .pipe(
        switchMap(() => this.tailor.get(id)),
        takeWhile((run) => RUN_BUSY.includes(run.status), true),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (run) => {
          this.run.set(run);
          if (run.status === 'failed') {
            this.error.set(run.error || 'The AI run failed. Retry picks it up from the last finished step.');
          } else if (run.status === 'matched' && this.autoWrite && run.drafts.length === 0) {
            this.autoWrite = false;
            this.write();
          } else if (run.status === 'ready' && run.drafts.length > 0) {
            this.refreshUsage();
          }
        },
        error: (error: unknown) => this.fail(error),
      });
  }

  private refreshUsage(): void {
    const selected = this.pkg()?.selectedResumeId ?? '';
    this.packages.get(this.postingId, selected).subscribe({
      next: (pkg) => this.pkg.set(pkg),
      error: () => undefined,
    });
  }

  private fail(error: unknown): void {
    this.working.set('');
    this.loading.set(false);
    if (error instanceof HttpErrorResponse && (error.status === 401 || error.status === 404)) {
      this.missing.set(true);
      return;
    }
    this.error.set(error instanceof Error && !(error instanceof HttpErrorResponse) ? error.message : messageOf(error));
  }
}
