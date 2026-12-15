import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { postingBlocks } from '../../../shared/format/posting';
import { JobCardView, webLink } from './job-card-data';

@Component({
  selector: 'app-card-posting',
  imports: [RouterLink],
  templateUrl: './card-posting.html',
  styleUrl: './card-posting.scss',
})
export class CardPostingTab {
  readonly view = input.required<JobCardView>();

  readonly sample = input(false);

  readonly blocks = computed(() => postingBlocks(this.view().posting?.body ?? ''));

  readonly link = computed(() => webLink(this.view().posting?.sourceUrl ?? ''));
}
