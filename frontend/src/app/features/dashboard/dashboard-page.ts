import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { ApplicationsApi, JobApplication } from '../../core/api/applications-api';
import { messageOf } from '../../core/auth/session';
import { ApplicationDashboard } from './application-dashboard';

@Component({
  selector: 'app-dashboard-page',
  imports: [RouterLink, ApplicationDashboard],
  templateUrl: './dashboard-page.html',
  styleUrl: './dashboard-page.scss',
})
export class DashboardPage {
  private readonly api = inject(ApplicationsApi);

  readonly loading = signal(true);

  readonly missing = signal(false);

  readonly error = signal('');

  readonly items = signal<JobApplication[]>([]);

  constructor() {
    this.api.list().subscribe({
      next: (items) => {
        this.items.set(items);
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
}
