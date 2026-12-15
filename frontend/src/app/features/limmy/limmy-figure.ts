import { Component, input } from '@angular/core';

export type LimmyMood = 'idle' | 'listen' | 'think' | 'talk';

/** The same layered mascot as the corner helper, with a pose for each part of the conversation. */
@Component({
  selector: 'app-limmy-figure',
  templateUrl: './limmy-figure.html',
  styleUrl: './limmy-figure.scss',
})
export class LimmyFigure {
  readonly mood = input<LimmyMood>('idle');
}
