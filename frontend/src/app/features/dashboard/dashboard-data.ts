import { ApplicationStatus, JobApplication, statusLabel } from '../../core/api/applications-api';
import { day, monthDay } from '../../shared/format/dates';
import { FORWARD } from '../applications/application-status';

export type Tone = 'forward' | 'rejected' | 'waiting' | 'withdrawn';

export const TONES: Tone[] = ['forward', 'rejected', 'waiting', 'withdrawn'];

export const TONE_LABELS: Record<Tone, string> = {
  forward: 'Moving forward',
  rejected: 'Rejected',
  waiting: 'Waiting on a reply',
  withdrawn: 'Withdrawn',
};

const STANDING: ApplicationStatus[] = ['offer', 'interview', 'moving_forward', 'rejected', 'no_reply', 'applied', 'withdrawn'];

const DAY = 86_400_000;

export const WEEK = 7 * DAY;

export interface SentApplication {
  id: string;
  title: string;
  company: string;
  status: ApplicationStatus;
  tone: Tone;
  time: number;
  estimate: number | null;
  frozen: boolean;
}

export interface Week {
  start: number;
  label: string;
  counts: Record<Tone, number>;
  total: number;
}

export interface Standing {
  status: ApplicationStatus;
  label: string;
  tone: Tone;
  count: number;
}

export function toneOf(status: ApplicationStatus): Tone {
  if (FORWARD.includes(status)) {
    return 'forward';
  }
  if (status === 'rejected' || status === 'withdrawn') {
    return status;
  }
  return 'waiting';
}

/** Every application past draft, oldest first, dated by when it was sent. */
export function sentOf(items: JobApplication[]): SentApplication[] {
  return items
    .filter((item) => item.status !== 'draft')
    .map((item) => ({
      id: item.id,
      title: item.title || 'Job posting',
      company: item.company,
      status: item.status,
      tone: toneOf(item.status),
      time: new Date(item.appliedAt || item.createdAt).getTime(),
      estimate: item.estimate,
      frozen: item.snappedAt !== null,
    }))
    .filter((item) => !Number.isNaN(item.time))
    .sort((a, b) => a.time - b.time);
}

/** Monday 00:00 UTC of the week holding this time. */
export function weekOf(time: number): number {
  const date = new Date(time);
  const midnight = Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), date.getUTCDate());
  return midnight - ((date.getUTCDay() + 6) % 7) * DAY;
}

/** One entry per week from the first send to the last, empty weeks included. */
export function weeksOf(sent: SentApplication[]): Week[] {
  if (sent.length === 0) {
    return [];
  }
  const first = weekOf(sent[0].time);
  const weeks: Week[] = [];
  for (let start = first; start <= weekOf(sent[sent.length - 1].time); start += WEEK) {
    weeks.push({ start, label: monthDay(start), counts: { forward: 0, rejected: 0, waiting: 0, withdrawn: 0 }, total: 0 });
  }
  for (const item of sent) {
    const week = weeks[Math.round((weekOf(item.time) - first) / WEEK)];
    week.counts[item.tone] += 1;
    week.total += 1;
  }
  return weeks;
}

export function standingOf(sent: SentApplication[]): Standing[] {
  return STANDING.map((status) => ({
    status,
    label: statusLabel(status),
    tone: toneOf(status),
    count: sent.filter((item) => item.status === status).length,
  })).filter((row) => row.count > 0);
}

export function median(values: number[]): number | null {
  if (values.length === 0) {
    return null;
  }
  const sorted = [...values].sort((a, b) => a - b);
  const middle = Math.floor(sorted.length / 2);
  const value = sorted.length % 2 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2;
  return Math.round(value * 10) / 10;
}

export function windowOf(sent: SentApplication[]): string {
  if (sent.length === 0) {
    return '';
  }
  const from = sent[0].time;
  const to = sent[sent.length - 1].time;
  const last = day(new Date(to).toISOString());
  if (from === to) {
    return last;
  }
  const sameYear = new Date(from).getUTCFullYear() === new Date(to).getUTCFullYear();
  return `${sameYear ? monthDay(from) : day(new Date(from).toISOString())} – ${last}`;
}

export function estimateText(item: SentApplication): string {
  return item.estimate === null ? '—' : `${item.estimate} ${item.frozen ? 'when sent' : 'now'}`;
}

/** Arrow keys walk a chart's points; Home and End jump to the ends. */
export function stepIndex(key: string, current: number | null, count: number): number | null {
  const at = current ?? count - 1;
  const next: Record<string, number> = { ArrowLeft: at - 1, ArrowRight: at + 1, Home: 0, End: count - 1 };
  return key in next ? Math.min(count - 1, Math.max(0, next[key])) : null;
}
