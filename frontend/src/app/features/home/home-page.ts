import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, effect, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { ProfileApi } from '../../core/api/profile-api';
import { Session, apiUnreachable, messageOf } from '../../core/auth/session';
import { JobCard } from '../applications/job-card/job-card';
import { DashboardPage } from '../dashboard/dashboard-page';
import { DashboardPreview } from './dashboard-preview';
import { SAMPLE_APPLICATIONS } from './sample-applications';
import { SAMPLE_CARD_VIEW } from './sample-card';
import { NEEDS, NeedStatus, kindOf } from './sample-resume';
import { SampleSheet } from './sample-sheet';

@Component({
  selector: 'app-home-page',
  imports: [RouterLink, DashboardPage, SampleSheet, JobCard, DashboardPreview],
  templateUrl: './home-page.html',
  styleUrl: './home-page.scss',
})
export class HomePage {
  private readonly profiles = inject(ProfileApi);

  private readonly session = inject(Session);

  readonly loading = signal(true);

  readonly missing = signal(false);

  readonly error = signal('');

  readonly picked = signal('');

  readonly needs = NEEDS;

  readonly groups: { status: NeedStatus; items: typeof NEEDS }[] = (['Matched', 'Partial', 'Missing'] as const).map(
    (status) => ({ status, items: NEEDS.filter((need) => need.status === status) }),
  );

  readonly matched = NEEDS.filter((need) => need.status === 'Matched').length;

  readonly partial = NEEDS.filter((need) => need.status === 'Partial').length;

  readonly gaps = NEEDS.filter((need) => need.status === 'Missing').length;

  readonly credit = this.matched + this.partial / 2;

  readonly score = Math.round((100 * this.credit) / NEEDS.length);

  readonly pickedNeed = computed(() => NEEDS.find((need) => need.id === this.picked()));

  readonly kindOf = kindOf;

  readonly sampleCard = SAMPLE_CARD_VIEW;

  readonly sampleApplications = SAMPLE_APPLICATIONS;

  constructor() {
    // Signing out stays on this route, so the profile check above does not run again.
    effect(() => {
      if (this.session.account() === null) {
        this.loading.set(false);
        this.missing.set(true);
        this.error.set('');
      }
    });
    this.profiles.get().subscribe({
      next: () => this.loading.set(false),
      error: (error: unknown) => {
        this.loading.set(false);
        if ((error instanceof HttpErrorResponse && error.status === 401) || apiUnreachable(error)) {
          this.missing.set(true);
        } else {
          this.error.set(messageOf(error));
        }
      },
    });
  }

  choose(need: string): void {
    this.picked.set(this.picked() === need ? '' : need);
  }
}
