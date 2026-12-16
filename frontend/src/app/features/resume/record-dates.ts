import { dateRange, monthYear } from '../../shared/format/dates';

const MONTHS = ['jan', 'feb', 'mar', 'apr', 'may', 'jun', 'jul', 'aug', 'sep', 'oct', 'nov', 'dec'];

type Token = { kind: 'month'; iso: string } | { kind: 'year'; year: number } | { kind: 'present' };

/**
 * What the person typed in a Dates field. Month dates are stored as dates. A range written with years only keeps
 * its words in `line`, because a month that was never written is not filled in.
 */
export interface TypedDates {
  startDate: string | null;
  endDate: string | null;
  current: boolean;
  line: string;
}

/** Null when the text is not a date range. */
export function readDates(text: string): TypedDates | null {
  const trimmed = text.trim();
  if (trimmed === '') {
    return { startDate: null, endDate: null, current: false, line: '' };
  }
  const parts = trimmed
    .split(/\s*(?:–|—|-|\bto\b)\s*/i)
    .map((part) => part.trim())
    .filter((part) => part !== '');
  if (parts.length === 0 || parts.length > 2) {
    return null;
  }
  const tokens = parts.map(token);
  if (tokens.some((item) => item === null)) {
    return null;
  }
  const [first, second] = tokens as Token[];
  if (!second) {
    switch (first.kind) {
      case 'present':
        return { startDate: null, endDate: null, current: true, line: '' };
      case 'month':
        return { startDate: null, endDate: first.iso, current: false, line: '' };
      default:
        return { startDate: null, endDate: null, current: false, line: String(first.year) };
    }
  }
  if (first.kind === 'present') {
    return null;
  }
  const current = second.kind === 'present';
  if (first.kind === 'month' && second.kind !== 'year') {
    const end = second.kind === 'month' ? second.iso : null;
    if (end !== null && end < first.iso) {
      return null;
    }
    return { startDate: first.iso, endDate: end, current, line: '' };
  }
  if (second.kind !== 'present' && yearOf(second) < yearOf(first)) {
    return null;
  }
  return { startDate: null, endDate: null, current, line: `${shown(first)} – ${shown(second)}` };
}

/** A line in a job's text that holds only its dates, such as "2024 - Present". */
export function isDateLine(line: string): boolean {
  const text = line.replace(/^\s*(?:[-*+•]|\d+[.)])\s+/, '').trim();
  if (text === '') {
    return false;
  }
  const read = readDates(text);
  return read !== null && /\d{4}/.test(text);
}

/** The dates to show for a job: stored months first, then a dates line from its text. */
export function jobDates(
  job: { startDate: string | null; endDate: string | null; current: boolean },
  body: string,
): string {
  if (job.startDate || job.endDate) {
    return dateRange(job.startDate, job.endDate, job.current);
  }
  const line = body.split('\n').find(isDateLine);
  if (line) {
    const read = readDates(line.replace(/^\s*(?:[-*+•]|\d+[.)])\s+/, ''));
    return read?.line || line.trim();
  }
  return job.current ? 'Present' : '';
}

function token(raw: string): Token | null {
  const text = raw.trim();
  if (/^(?:present|current|now)$/i.test(text)) {
    return { kind: 'present' };
  }
  const named = /^([a-z]+)\.?\s+(\d{4})$/i.exec(text);
  if (named) {
    const word = named[1].toLowerCase();
    const index = MONTHS.indexOf(word.slice(0, 3));
    if (index < 0 || word.length > 9) {
      return null;
    }
    return { kind: 'month', iso: `${named[2]}-${String(index + 1).padStart(2, '0')}-01` };
  }
  const numeric = /^(\d{1,2})\/(\d{4})$/.exec(text);
  if (numeric) {
    const month = Number(numeric[1]);
    return month >= 1 && month <= 12 ? { kind: 'month', iso: `${numeric[2]}-${String(month).padStart(2, '0')}-01` } : null;
  }
  const year = /^(\d{4})$/.exec(text);
  return year ? { kind: 'year', year: Number(year[1]) } : null;
}

function yearOf(item: Token): number {
  return item.kind === 'year' ? item.year : item.kind === 'month' ? Number(item.iso.slice(0, 4)) : 9999;
}

function shown(item: Token): string {
  switch (item.kind) {
    case 'present':
      return 'Present';
    case 'month':
      return monthYear(item.iso);
    default:
      return String(item.year);
  }
}
