import { Component, inject, signal } from '@angular/core';

import { AuthApi } from '../../core/auth/auth-api';

const LABELS: Record<string, string> = {
  google: 'Google',
  github: 'GitHub',
  linkedin: 'LinkedIn',
};

const ALL = ['google', 'github', 'linkedin'];

@Component({
  selector: 'app-social-sign-in',
  templateUrl: './social-sign-in.html',
  styleUrl: './social-sign-in.scss',
})
export class SocialSignIn {
  private readonly api = inject(AuthApi);

  readonly providers = signal<string[]>(ALL);

  constructor() {
    this.api.providers().subscribe({
      next: (body) => {
        const known = (body.providers ?? []).filter((id) => id in LABELS);
        this.providers.set(known.length ? known : ALL);
      },
      error: () => this.providers.set(ALL),
    });
  }

  label(id: string): string {
    return LABELS[id] ?? id;
  }
}
