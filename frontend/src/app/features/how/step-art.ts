import { Component, input } from '@angular/core';

export type Step = 'upload' | 'job' | 'tailor' | 'gaps' | 'email' | 'dashboard';

interface Line {
  width: number;
  hit?: boolean;
}

/** A sample picture of one step. Decorative: the step's own text says the same thing. */
@Component({
  selector: 'app-step-art',
  templateUrl: './step-art.html',
  styleUrl: './step-art.scss',
  host: { 'aria-hidden': 'true' },
})
export class StepArt {
  readonly step = input.required<Step>();

  /** The master holds everything; the three lines this posting asks about are lit. */
  protected readonly master: Line[] = [88, 64, 92, 71, 83, 58, 90, 67, 79, 61, 86, 70, 75, 55].map((width, index) => ({
    width,
    hit: index === 2 || index === 6 || index === 10,
  }));

  /** The tailored page keeps those three first. */
  protected readonly tailored: Line[] = [
    { width: 92, hit: true },
    { width: 90, hit: true },
    { width: 86, hit: true },
    { width: 72 },
    { width: 64 },
  ];

  /** Sent per week as [moving forward, rejected, no reply yet]. */
  protected readonly weeks = [
    [1, 1, 0],
    [0, 2, 0],
    [1, 0, 1],
    [1, 0, 0],
    [1, 1, 1],
    [0, 2, 0],
    [1, 1, 0],
    [1, 0, 0],
    [0, 1, 3],
    [0, 0, 3],
  ];
}
