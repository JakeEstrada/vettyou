import { Component, computed, input, signal } from '@angular/core';

import { TONE_LABELS, TONES, Week, stepIndex } from './dashboard-data';

const W = 560;
const H = 220;
const LEFT = 30;
const RIGHT = W - 8;
const TOP = 12;
const BOTTOM = H - 28;

@Component({
  selector: 'app-sent-chart',
  templateUrl: './sent-chart.html',
  styleUrl: './sent-chart.scss',
})
export class SentChart {
  readonly weeks = input<Week[]>([]);

  readonly active = signal<number | null>(null);

  readonly chart = computed(() => {
    const weeks = this.weeks();
    const peak = Math.max(1, ...weeks.map((week) => week.total));
    const step = Math.max(1, Math.ceil(peak / 4));
    const top = step * Math.ceil(peak / step);
    const band = (RIGHT - LEFT) / Math.max(1, weeks.length);
    const width = Math.min(34, band * 0.6);
    const y = (value: number) => BOTTOM - (value / top) * (BOTTOM - TOP);
    const ticks = [];
    for (let value = 0; value <= top; value += step) {
      ticks.push({ value, y: y(value) });
    }
    const every = weeks.length > 8 ? 2 : 1;
    const bars = weeks.map((week, index) => {
      const x = LEFT + band * index + (band - width) / 2;
      let stacked = 0;
      const parts = TONES.filter((tone) => week.counts[tone] > 0).map((tone) => {
        const below = y(stacked);
        stacked += week.counts[tone];
        return { tone, y: y(stacked), height: below - y(stacked) };
      });
      return {
        slot: LEFT + band * index,
        x,
        width,
        center: x + width / 2,
        top: y(week.total),
        parts,
        label: index % every === 0 ? week.label : '',
      };
    });
    return { width: W, height: H, left: LEFT, right: RIGHT, top: TOP, bottom: BOTTOM, band, ticks, bars };
  });

  readonly tip = computed(() => {
    const index = this.active();
    const week = index === null ? undefined : this.weeks()[index];
    if (index === null || !week) {
      return null;
    }
    const bar = this.chart().bars[index];
    const left = (bar.center / W) * 100;
    return {
      left,
      top: (bar.top / H) * 100,
      side: left > 70 ? 'end' : left < 30 ? 'start' : 'middle',
      title: `Week of ${week.label}`,
      total: `${week.total} sent`,
      rows: TONES.filter((tone) => week.counts[tone] > 0).map((tone) => ({
        tone,
        label: TONE_LABELS[tone],
        count: week.counts[tone],
      })),
    };
  });

  track(event: PointerEvent): void {
    const box = (event.currentTarget as Element).getBoundingClientRect();
    if (box.width === 0) {
      return;
    }
    const x = ((event.clientX - box.left) / box.width) * W;
    const index = Math.floor((x - LEFT) / this.chart().band);
    this.active.set(index >= 0 && index < this.weeks().length ? index : null);
  }

  step(event: KeyboardEvent): void {
    const next = stepIndex(event.key, this.active(), this.weeks().length);
    if (next !== null) {
      event.preventDefault();
      this.active.set(next);
    }
  }
}
