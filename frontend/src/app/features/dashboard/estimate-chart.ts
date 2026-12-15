import { Component, computed, input, signal } from '@angular/core';

import { statusLabel } from '../../core/api/applications-api';
import { day, monthDay } from '../../shared/format/dates';
import { SentApplication, WEEK, estimateText, stepIndex, weekOf } from './dashboard-data';

const W = 560;
const H = 220;
const LEFT = 30;
const RIGHT = W - 8;
const TOP = 12;
const BOTTOM = H - 28;

@Component({
  selector: 'app-estimate-chart',
  templateUrl: './estimate-chart.html',
  styleUrl: './estimate-chart.scss',
})
export class EstimateChart {
  /** Sent applications that have an estimate, oldest first. */
  readonly points = input<SentApplication[]>([]);

  readonly active = signal<number | null>(null);

  readonly chart = computed(() => {
    const points = this.points();
    const from = points.length ? weekOf(points[0].time) : 0;
    const to = points.length ? weekOf(points[points.length - 1].time) + WEEK : WEEK;
    const x = (time: number) => LEFT + ((time - from) / (to - from)) * (RIGHT - LEFT);
    const y = (value: number) => BOTTOM - (value / 100) * (BOTTOM - TOP);
    const starts = [];
    for (let start = from; start < to; start += WEEK) {
      starts.push(start);
    }
    const every = starts.length > 8 ? 2 : 1;
    const dots = points.map((point) => ({
      point,
      x: x(point.time),
      y: y(point.estimate ?? 0),
      sent: day(new Date(point.time).toISOString()),
      status: statusLabel(point.status),
    }));
    const line = dots.map((dot, index) => `${index ? 'L' : 'M'}${dot.x.toFixed(1)} ${dot.y.toFixed(1)}`).join(' ');
    const ends = dots.length ? [dots[0].x, dots[dots.length - 1].x] : [LEFT, LEFT];
    return {
      width: W,
      height: H,
      left: LEFT,
      right: RIGHT,
      top: TOP,
      bottom: BOTTOM,
      ticks: [0, 25, 50, 75, 100].map((value) => ({ value, y: y(value) })),
      weeks: starts.map((start, index) => ({
        start,
        x: x(start + WEEK / 2),
        label: index % every === 0 ? monthDay(start) : '',
      })),
      dots,
      line,
      area: dots.length ? `${line} L${ends[1].toFixed(1)} ${BOTTOM} L${ends[0].toFixed(1)} ${BOTTOM} Z` : '',
    };
  });

  readonly tip = computed(() => {
    const index = this.active();
    const dot = index === null ? undefined : this.chart().dots[index];
    if (!dot) {
      return null;
    }
    const left = (dot.x / W) * 100;
    return {
      x: dot.x,
      left,
      top: (dot.y / H) * 100,
      side: left > 70 ? 'end' : left < 30 ? 'start' : 'middle',
      title: dot.point.title,
      company: dot.point.company,
      estimate: `Vettyou estimate ${estimateText(dot.point)}`,
      status: dot.status,
      tone: dot.point.tone,
      sent: `Sent ${dot.sent}`,
    };
  });

  track(event: PointerEvent): void {
    const box = (event.currentTarget as Element).getBoundingClientRect();
    const dots = this.chart().dots;
    if (box.width === 0 || dots.length === 0) {
      return;
    }
    const x = ((event.clientX - box.left) / box.width) * W;
    let nearest = 0;
    dots.forEach((dot, index) => {
      if (Math.abs(dot.x - x) < Math.abs(dots[nearest].x - x)) {
        nearest = index;
      }
    });
    this.active.set(nearest);
  }

  step(event: KeyboardEvent): void {
    const next = stepIndex(event.key, this.active(), this.points().length);
    if (next !== null) {
      event.preventDefault();
      this.active.set(next);
    }
  }
}
