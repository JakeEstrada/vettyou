import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { day } from '../../../shared/format/dates';
import { JobCardView, mailLabel, senderOf } from './job-card-data';

@Component({
  selector: 'app-card-mail',
  imports: [RouterLink],
  templateUrl: './card-mail.html',
  styleUrl: './card-mail.scss',
})
export class CardMail {
  readonly view = input.required<JobCardView>();

  readonly level = input(3);

  readonly sample = input(false);

  protected readonly day = day;

  protected readonly label = mailLabel;

  protected readonly sender = senderOf;
}
