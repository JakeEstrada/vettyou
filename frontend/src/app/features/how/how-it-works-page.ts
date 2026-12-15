import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Session } from '../../core/auth/session';
import { StepArt } from './step-art';

@Component({
  selector: 'app-how-it-works-page',
  imports: [RouterLink, StepArt],
  templateUrl: './how-it-works-page.html',
  styleUrl: './how-it-works-page.scss',
})
export class HowItWorksPage {
  protected readonly session = inject(Session);
}
