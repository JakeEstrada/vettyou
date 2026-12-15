import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { OpsApi } from '../../core/api/ops-api';
import { Session } from '../../core/auth/session';

@Component({
  selector: 'app-account-page',
  imports: [RouterLink],
  templateUrl: './account-page.html',
})
export class AccountPage {
  protected readonly session = inject(Session);

  private readonly ops = inject(OpsApi);

  /** Only accounts the server lets read capacity get the link; everyone else gets a 404 and no link. */
  protected readonly operator = signal(false);

  constructor() {
    this.ops.snapshot().subscribe({
      next: () => this.operator.set(true),
      error: () => this.operator.set(false),
    });
  }
}
