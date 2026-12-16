import { Component, computed, input } from '@angular/core';

import { ApplicationStatus, JobApplication } from '../../core/api/applications-api';
import { SentApplication, TONE_LABELS, TONES, Tone, median, sentOf, weeksOf, windowOf } from './dashboard-data';
import { EstimateChart } from './estimate-chart';
import { SentChart } from './sent-chart';

/** Totals and charts for sent applications. Which job sits where is the board's job. */
@Component({
  selector: 'app-application-dashboard',
  imports: [SentChart, EstimateChart],
  templateUrl: './application-dashboard.html',
  styleUrl: './application-dashboard.scss',
})
export class ApplicationDashboard {
  readonly items = input<JobApplication[]>([]);

  readonly sent = computed(() => sentOf(this.items()));

  readonly weeks = computed(() => weeksOf(this.sent()));

  readonly scored = computed(() => this.sent().filter((item) => item.estimate !== null));

  readonly window = computed(() => windowOf(this.sent()));

  readonly forward = computed(() => this.withTone('forward'));

  readonly rejected = computed(() => this.withTone('rejected'));

  readonly waiting = computed(() => this.withTone('waiting').length);

  readonly heard = computed(() => this.forward().length + this.rejected().length);

  readonly medianEstimate = computed(() => median(this.scored().map((item) => item.estimate ?? 0)));

  readonly stages = computed(() => {
    if (this.sent().length === 0) {
      return 'Nothing sent yet';
    }
    const parts = [this.plural('offer'), this.plural('interview')].filter((part) => part !== '');
    return parts.length ? parts.join(' · ') : 'No interview or offer yet';
  });

  readonly tones = computed(() =>
    TONES.filter((tone) => tone !== 'withdrawn' || this.sent().some((item) => item.tone === tone)).map((tone) => ({
      tone,
      label: TONE_LABELS[tone],
    })),
  );

  readonly summary = computed(() => {
    const sent = this.sent().length;
    if (sent === 0) {
      return 'No sent applications yet. An application shows here once a confirmed email moves it past draft.';
    }
    return (
      `Among ${sent} ${sent === 1 ? 'application' : 'applications'} sent ${this.window()}, ${this.heard()} heard back: ` +
      `${this.forward().length} moving forward and ${this.rejected().length} rejected.`
    );
  });

  private withTone(tone: Tone): SentApplication[] {
    return this.sent().filter((item) => item.tone === tone);
  }

  private plural(status: ApplicationStatus): string {
    const count = this.sent().filter((item) => item.status === status).length;
    return count === 0 ? '' : `${count} ${status}${count === 1 ? '' : 's'}`;
  }
}
