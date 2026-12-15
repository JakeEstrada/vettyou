import { Component, computed, input, model, output, TemplateRef } from '@angular/core';
import { RouterLink } from '@angular/router';

import { JobApplication } from '../../../core/api/applications-api';
import { day } from '../../../shared/format/dates';
import { CardBreakdown } from './card-breakdown';
import { CardMail } from './card-mail';
import { CardNotes } from './card-notes';
import { CardOverview } from './card-overview';
import { CardPostingTab } from './card-posting';
import { CardResumeTab } from './card-resume';
import {
  CARD_TABS,
  CardTab,
  JobCardView,
  groupsOf,
  headlineOf,
  lastActivityOf,
  scoreOf,
  sourceOf,
  stepsOf,
  webLink,
} from './job-card-data';

let nextId = 0;

/** One job: where the application stands, the estimate it was sent with, and a tab for each part of it. */
@Component({
  selector: 'app-job-card',
  imports: [RouterLink, CardOverview, CardBreakdown, CardResumeTab, CardPostingTab, CardMail, CardNotes],
  templateUrl: './job-card.html',
  styleUrl: './job-card.scss',
})
export class JobCard {
  readonly view = input.required<JobCardView>();

  /** A landing-page sample: no app links, and notes are read-only. */
  readonly sample = input(false);

  /** Heading level of the job title; sections inside the tabs sit one below it. */
  readonly level = input<2 | 3>(3);

  readonly tab = model<CardTab>('overview');

  /** Shown on the Tailored resume tab in place of the PDF preview. */
  readonly resumeArt = input<TemplateRef<unknown> | null>(null);

  readonly saved = output<JobApplication>();

  protected readonly uid = `job-card-${++nextId}`;

  protected readonly tabs = CARD_TABS;

  protected readonly day = day;

  readonly item = computed(() => this.view().application);

  readonly where = computed(() =>
    [this.item().company, this.item().location, this.item().pay].filter((part) => part.trim() !== '').join(' · '),
  );

  readonly headline = computed(() => headlineOf(this.item(), this.view().mail));

  readonly score = computed(() => scoreOf(this.view()));

  readonly groups = computed(() => {
    const resume = this.view().resume;
    return resume ? groupsOf(resume.requirements) : [];
  });

  readonly steps = computed(() => stepsOf(this.item(), this.view().mail));

  readonly postingLink = computed(() => webLink(this.view().posting?.sourceUrl ?? ''));

  readonly lastActivity = computed(() => lastActivityOf(this.item(), this.view().mail));

  readonly source = computed(() => sourceOf(this.view().posting));

  readonly mailCount = computed(() => {
    const mail = this.view().mail;
    return mail ? mail.confirmed.length + mail.waiting.length : 0;
  });

  select(tab: CardTab): void {
    this.tab.set(tab);
  }

  onKey(event: KeyboardEvent, index: number): void {
    const last = this.tabs.length - 1;
    const next =
      event.key === 'ArrowRight'
        ? (index + 1) % this.tabs.length
        : event.key === 'ArrowLeft'
          ? (index + last) % this.tabs.length
          : event.key === 'Home'
            ? 0
            : event.key === 'End'
              ? last
              : -1;
    if (next < 0) {
      return;
    }
    event.preventDefault();
    this.tab.set(this.tabs[next].id);
    const list = (event.currentTarget as HTMLElement).parentElement;
    list?.querySelectorAll<HTMLElement>('[role="tab"]')[next]?.focus();
  }
}
