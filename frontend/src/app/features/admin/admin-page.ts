import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { AccountDirectory, OpsApi } from '../../core/api/ops-api';
import { messageOf } from '../../core/auth/session';

@Component({
  selector: 'app-admin-page',
  imports: [DatePipe, RouterLink],
  templateUrl: './admin-page.html',
  styleUrl: './admin-page.scss',
})
export class AdminPage {
  private readonly api = inject(OpsApi);

  readonly directory = signal<AccountDirectory | null>(null);

  readonly loading = signal(true);

  readonly missing = signal(false);

  readonly hidden = signal(false);

  readonly error = signal('');

  constructor() {
    this.api.accounts().subscribe({
      next: (directory) => {
        this.directory.set(directory);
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

  protected signedInWith(row: AccountDirectory['accounts'][number]): string {
    const ways = row.providers.map((provider) => providerName(provider));
    if (row.hasPassword) {
      ways.unshift('Password');
    }
    return ways.length > 0 ? ways.join(', ') : 'None';
  }
}

function providerName(provider: string): string {
  if (provider === 'google') {
    return 'Google';
  }
  if (provider === 'github') {
    return 'GitHub';
  }
  if (provider === 'linkedin') {
    return 'LinkedIn';
  }
  return provider;
}
