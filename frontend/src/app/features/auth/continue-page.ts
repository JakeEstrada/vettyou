import { Component, inject } from '@angular/core';
import { Router } from '@angular/router';

import { AuthApi } from '../../core/auth/auth-api';
import { Session } from '../../core/auth/session';
import { StartPage } from '../../core/auth/start-page';

@Component({
  selector: 'app-continue-page',
  templateUrl: './continue-page.html',
})
export class ContinuePage {
  private readonly api = inject(AuthApi);

  private readonly session = inject(Session);

  private readonly start = inject(StartPage);

  private readonly router = inject(Router);

  constructor() {
    this.api.me().subscribe({
      next: (account) => {
        this.session.adopt(account);
        this.start.after().subscribe((url) => void this.router.navigateByUrl(url));
      },
      error: () => void this.router.navigateByUrl('/login?error=failed'),
    });
  }
}
