import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { STATUS_LABELS } from '../../jobs/requirement-item';
import { JobCardView, groupsOf, noResumeText } from './job-card-data';

@Component({
  selector: 'app-card-breakdown',
  imports: [RouterLink],
  templateUrl: './card-breakdown.html',
  styleUrl: './card-breakdown.scss',
})
export class CardBreakdown {
  readonly view = input.required<JobCardView>();

  readonly level = input(3);

  readonly sample = input(false);

  protected readonly labels = STATUS_LABELS;

  readonly groups = computed(() => groupsOf(this.view().resume?.requirements ?? []).filter((group) => group.items.length > 0));

  readonly passed = computed(() => (this.view().resume?.checks ?? []).filter((check) => check.passed).length);

  readonly missing = computed(() => noResumeText(this.view()));
}
