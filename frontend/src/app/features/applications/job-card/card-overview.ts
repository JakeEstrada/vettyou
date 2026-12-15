import { Component, computed, input } from '@angular/core';

import { day } from '../../../shared/format/dates';
import { JobCardView, activityOf } from './job-card-data';

@Component({
  selector: 'app-card-overview',
  templateUrl: './card-overview.html',
  styleUrl: './card-overview.scss',
})
export class CardOverview {
  readonly view = input.required<JobCardView>();

  readonly level = input(3);

  protected readonly day = day;

  readonly activity = computed(() => activityOf(this.view().application, this.view().mail));

  readonly postingLine = computed(() => {
    const posting = this.view().posting;
    return posting === undefined ? 'Loading…' : posting === null ? 'Not saved' : 'Saved';
  });

  readonly resumeLine = computed(() => {
    const resume = this.view().resume;
    if (resume === undefined) {
      return 'Loading…';
    }
    if (resume === null) {
      return 'None yet';
    }
    return `Version ${resume.version}, ${resume.sent ? 'sent' : 'not sent'}`;
  });

  readonly mailLine = computed(() => {
    const mail = this.view().mail;
    if (mail === undefined) {
      return 'Loading…';
    }
    if (mail === null) {
      return 'Could not load';
    }
    const waiting = mail.waiting.length > 0 ? ` · ${mail.waiting.length} waiting for you` : '';
    return `${mail.confirmed.length} confirmed${waiting}`;
  });
}
