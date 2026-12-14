import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';

import { OpsApi, OpsSnapshot } from '../../core/api/ops-api';
import { messageOf } from '../../core/auth/session';

@Component({
  selector: 'app-capacity-page',
  templateUrl: './capacity-page.html',
  styleUrl: './capacity-page.scss',
})
export class CapacityPage {
  private readonly api = inject(OpsApi);

  readonly snapshot = signal<OpsSnapshot | null>(null);

  readonly loading = signal(true);

  readonly missing = signal(false);

  readonly hidden = signal(false);

  readonly error = signal('');

  constructor() {
    this.api.snapshot().subscribe({
      next: (snapshot) => {
        this.snapshot.set(snapshot);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.loading.set(false);
        if (error instanceof HttpErrorResponse && error.status === 401) {
          this.missing.set(true);
        } else if (error instanceof HttpErrorResponse && error.status === 404) {
          this.hidden.set(true);
        } else {
          this.error.set(messageOf(error));
        }
      },
    });
  }

  cpu(load: number | null): string {
    if (load == null) {
      return 'not sampled';
    }
    return `${Math.round(load * 100)}%`;
  }

  wait(seconds: number | null): string {
    if (seconds == null) {
      return 'none';
    }
    return `${seconds} seconds`;
  }

  ms(value: number | null): string {
    if (value == null) {
      return 'not enough finished jobs';
    }
    return `${value} ms`;
  }
}
