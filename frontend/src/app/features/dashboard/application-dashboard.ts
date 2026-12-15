import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { ApplicationStatus, JobApplication, statusLabel } from '../../core/api/applications-api';
import { day } from '../../shared/format/dates';
import {
  SentApplication,
  TONE_LABELS,
  TONES,
  Tone,
  estimateText,
  median,
  sentOf,
  standingOf,
  weeksOf,
  windowOf,
} from './dashboard-data';
import { EstimateChart } from './estimate-chart';
import { SentChart } from './sent-chart';

const LISTED = 5;

export interface DashboardRow {
  id: string;
  title: string;
  meta: string;
  estimate: string;
}

@Component({
  selector: 'app-application-dashboard',
  imports: [NgTemplateOutlet, RouterLink, SentChart, EstimateChart],
  templateUrl: './application-dashboard.html',
  styleUrl: './application-dashboard.scss',
})
export class ApplicationDashboard {
  readonly items = input<JobApplication[]>([]);

  /** Link each listed job to its card. Off for the landing page's sample. */
  readonly links = input(false);

  readonly sent = computed(() => sentOf(this.items()));

  readonly weeks = computed(() => weeksOf(this.sent()));

  readonly scored = computed(() => this.sent().filter((item) => item.estimate !== null));

  readonly standing = computed(() => standingOf(this.sent()));

  readonly window = computed(() => windowOf(this.sent()));

  readonly forward = computed(() => this.withTone('forward'));

  readonly rejected = computed(() => this.withTone('rejected'));

  readonly waiting = computed(() => this.withTone('waiting').length);

  readonly heard = computed(() => this.forward().length + this.rejected().length);

  readonly medianEstimate = computed(() => median(this.scored().map((item) => item.estimate ?? 0)));

  readonly stages = computed(() => {
    const parts = [this.plural('offer'), this.plural('interview')].filter((part) => part !== '');
    return parts.length ? parts.join(' · ') : 'No interview or offer yet';
  });

  readonly tones = computed(() =>
    TONES.filter((tone) => tone !== 'withdrawn' || this.sent().some((item) => item.tone === tone)).map((tone) => ({
      tone,
      label: TONE_LABELS[tone],
    })),
  );

  readonly forwardRows = computed(() => this.rows(this.forward(), true));

  readonly rejectedRows = computed(() => this.rows(this.rejected(), false));

  readonly summary = computed(() => {
    const sent = this.sent().length;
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

  private rows(items: SentApplication[], withStatus: boolean): { shown: DashboardRow[]; more: number } {
    const newest = [...items].reverse();
    return {
      shown: newest.slice(0, LISTED).map((item) => ({
        id: item.id,
        title: item.title,
        meta: [item.company, withStatus ? statusLabel(item.status) : '', day(new Date(item.time).toISOString())]
          .filter((part) => part.trim() !== '')
          .join(' · '),
        estimate: estimateText(item),
      })),
      more: Math.max(0, newest.length - LISTED),
    };
  }
}
