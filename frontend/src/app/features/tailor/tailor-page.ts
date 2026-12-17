import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormArray, FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { timer } from 'rxjs';
import { switchMap, takeWhile } from 'rxjs/operators';

import { DraftBullet, DraftView, Scoreboard, TailorApi, TailorRun } from '../../core/api/tailor-api';
import { messageOf } from '../../core/auth/session';

const BUSY = ['analyzing', 'writing', 'reviewing'];

interface BulletControls {
  employer: FormControl<string>;
  title: FormControl<string>;
  dates: FormControl<string>;
  text: FormControl<string>;
  sourceIds: FormControl<string>;
}

@Component({
  selector: 'app-tailor-page',
  imports: [RouterLink, DatePipe, ReactiveFormsModule],
  templateUrl: './tailor-page.html',
  styleUrl: './tailor-page.scss',
})
export class TailorPage implements OnInit {
  private readonly api = inject(TailorApi);

  private readonly destroyRef = inject(DestroyRef);

  readonly postingId = inject(ActivatedRoute).snapshot.paramMap.get('id') ?? '';

  readonly run = signal<TailorRun | null>(null);

  readonly error = signal('');

  readonly editing = signal<number | null>(null);

  readonly form = new FormArray<FormGroup<BulletControls>>([]);

  ngOnInit(): void {
    this.api.latest(this.postingId).subscribe({
      next: (run) => {
        if (!run) {
          return;
        }
        this.run.set(run);
        if (BUSY.includes(run.status)) {
          this.watch(run.id);
        }
      },
      error: (error: unknown) => this.error.set(messageOf(error)),
    });
  }

  busy(): boolean {
    const status = this.run()?.status;
    return status != null && BUSY.includes(status);
  }

  hasNearest(): boolean {
    return (this.run()?.matches ?? []).some((row) => row.nearest.length > 0);
  }

  estimate(board: Scoreboard | null | undefined): string {
    const earned = board?.required?.earned;
    const possible = board?.required?.possible;
    if (earned == null || possible == null || possible === 0) {
      return '—';
    }
    return `${Math.round((earned / possible) * 100)}`;
  }

  points(value: number | null | undefined): string {
    if (value == null) {
      return 'N/A';
    }
    return Number.isInteger(value) ? String(value) : value.toFixed(1);
  }

  match(): void {
    this.error.set('');
    this.api.start(this.postingId).subscribe({
      next: (run) => this.watch(run.id),
      error: (error: unknown) => this.error.set(messageOf(error)),
    });
  }

  write(): void {
    const run = this.run();
    if (!run) {
      return;
    }
    this.error.set('');
    this.api.write(run.id).subscribe({
      next: (next) => this.watch(next.id),
      error: (error: unknown) => this.error.set(messageOf(error)),
    });
  }

  stop(): void {
    const run = this.run();
    if (!run) {
      return;
    }
    this.error.set('');
    this.api.cancel(run.id).subscribe({
      next: (next) => this.run.set(next),
      error: (error: unknown) => this.error.set(messageOf(error)),
    });
  }

  retry(): void {
    const run = this.run();
    if (!run) {
      return;
    }
    this.error.set('');
    this.api.retry(run.id).subscribe({
      next: (next) => {
        this.run.set(next);
        if (BUSY.includes(next.status)) {
          this.watch(next.id);
        }
      },
      error: (error: unknown) => this.error.set(messageOf(error)),
    });
  }

  startEdit(draft: DraftView): void {
    this.editing.set(draft.version);
    this.form.clear();
    for (const bullet of draft.bullets) {
      this.form.push(
        new FormGroup<BulletControls>({
          employer: new FormControl(bullet.employer, { nonNullable: true }),
          title: new FormControl(bullet.title, { nonNullable: true }),
          dates: new FormControl(bullet.dates, { nonNullable: true }),
          text: new FormControl(bullet.text, { nonNullable: true }),
          sourceIds: new FormControl(bullet.sourceIds.join(','), { nonNullable: true }),
        }),
      );
    }
  }

  saveEdit(): void {
    const run = this.run();
    if (!run) {
      return;
    }
    const bullets: DraftBullet[] = this.form.controls.map((group, index) => ({
      id: 'B' + (index + 1),
      employer: group.controls.employer.value,
      title: group.controls.title.value,
      dates: group.controls.dates.value,
      text: group.controls.text.value,
      sourceIds: group.controls.sourceIds.value.split(',').map((id: string) => id.trim()).filter(Boolean),
    }));
    this.api.edit(run.id, bullets).subscribe({
      next: (next) => {
        this.run.set(next);
        this.editing.set(null);
      },
      error: (error: unknown) => this.error.set(messageOf(error)),
    });
  }

  review(version: number): void {
    const run = this.run();
    if (!run) {
      return;
    }
    this.error.set('');
    this.api.review(run.id, version).subscribe({
      next: (next) => this.watch(next.id),
      error: (error: unknown) => this.error.set(messageOf(error)),
    });
  }

  private watch(id: string): void {
    timer(0, 1500)
      .pipe(
        switchMap(() => this.api.get(id)),
        takeWhile((run) => BUSY.includes(run.status), true),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (run) => {
          this.run.set(run);
          if (run.status === 'failed') {
            this.error.set(run.error || 'The run failed.');
          }
        },
        error: (error: unknown) =>
          this.error.set(error instanceof HttpErrorResponse && error.status === 404 ? 'That run was not found.' : messageOf(error)),
      });
  }
}
