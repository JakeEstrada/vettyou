import { JobApplication, statusLabel } from '../../../core/api/applications-api';
import { MatchStatus, RequirementMatch } from '../../../core/api/job-posting-api';
import { ApplicationMail, MAIL_CATEGORY_LABEL, MailMessage } from '../../../core/api/mail-api';
import { TailoredResume, TailoredResumeSummary } from '../../../core/api/tailored-resume-api';
import { day } from '../../../shared/format/dates';
import { REPLIES, StatusTone, labelOf, toneOf } from '../application-status';

export type CardTab = 'overview' | 'ats' | 'resume' | 'posting' | 'email' | 'notes';

export const CARD_TABS: { id: CardTab; label: string }[] = [
  { id: 'overview', label: 'Overview' },
  { id: 'ats', label: 'ATS breakdown' },
  { id: 'resume', label: 'Tailored resume' },
  { id: 'posting', label: 'Job posting' },
  { id: 'email', label: 'Email' },
  { id: 'notes', label: 'Notes' },
];

export interface CardRequirement {
  id: string;
  ask: string;
  status: MatchStatus;
  /** The person's own words that back it, or why nothing does. */
  shows: string;
}

export interface CardCheck {
  label: string;
  passed: boolean;
  detail: string;
}

export interface CardVersion {
  id: string;
  version: number;
  createdAt: string;
  total: number | null;
  sent: boolean;
}

/** The resume version a card shows: the one that was sent, or the newest when none was. */
export interface CardResume {
  id: string;
  version: number;
  createdAt: string;
  total: number | null;
  sent: boolean;
  formula: string;
  requirements: CardRequirement[];
  checks: CardCheck[];
  plainText: string;
  pages: number;
  versions: CardVersion[];
}

export interface CardPosting {
  body: string;
  sourceUrl: string;
}

export type CardPart = 'mail' | 'resume' | 'posting';

/** Everything on one job card. A part is `undefined` while it loads and `null` when there is none. */
export interface JobCardView {
  application: JobApplication;
  mail?: ApplicationMail | null;
  resume?: CardResume | null;
  posting?: CardPosting | null;
  errors?: Partial<Record<CardPart, string>>;
}

export type GroupKey = 'shown' | 'partial' | 'needs' | 'missing';

export interface CardGroup {
  key: GroupKey;
  label: string;
  items: CardRequirement[];
}

const GROUPS: { key: GroupKey; label: string; statuses: MatchStatus[] }[] = [
  { key: 'shown', label: 'Shown', statuses: ['direct', 'met'] },
  { key: 'partial', label: 'Partial', statuses: ['partial'] },
  { key: 'needs', label: 'Needs you', statuses: ['unconfirmed', 'unclear'] },
  { key: 'missing', label: 'Missing', statuses: ['not_shown', 'gap', 'hidden'] },
];

export function groupsOf(requirements: CardRequirement[]): CardGroup[] {
  return GROUPS.map((group) => ({
    key: group.key,
    label: group.label,
    items: requirements.filter((item) => group.statuses.includes(item.status)),
  }));
}

export function requirementsOf(requirements: RequirementMatch[]): CardRequirement[] {
  return requirements.map((item) => ({
    id: item.id,
    ask: item.skill || item.quote,
    status: item.status,
    shows: firstExcerpt(item) || item.note,
  }));
}

function firstExcerpt(item: RequirementMatch): string {
  for (const part of item.parts) {
    const cite = part.evidence.find((evidence) => evidence.excerpt.trim() !== '');
    if (cite) {
      return cite.excerpt;
    }
  }
  return '';
}

/** The sent version when there is one; otherwise the newest. Summaries come newest first. */
export function pickVersion(item: JobApplication, versions: TailoredResumeSummary[]): TailoredResumeSummary | null {
  if (item.sentResumeVersion !== null) {
    return versions.find((version) => version.version === item.sentResumeVersion) ?? null;
  }
  return versions[0] ?? null;
}

export function resumeOf(item: JobApplication, versions: TailoredResumeSummary[], full: TailoredResume): CardResume {
  const sent = item.sentResumeVersion === full.version;
  return {
    id: full.id,
    version: full.version,
    createdAt: full.createdAt,
    total: sent && item.snappedAt ? item.estimate : full.score.total,
    sent,
    formula: full.score.formula,
    requirements: requirementsOf(full.requirements),
    checks: full.checks.map((check) => ({ label: check.label, passed: check.passed, detail: check.detail })),
    plainText: full.plainText,
    pages: full.pages,
    versions: versions.map((version) => ({
      id: version.id,
      version: version.version,
      createdAt: version.createdAt,
      total: version.total,
      sent: version.version === item.sentResumeVersion,
    })),
  };
}

export function noResumeText(view: JobCardView): string {
  if (view.errors?.resume) {
    return `Could not load the tailored resume. ${view.errors.resume}`;
  }
  return view.application.postingId
    ? 'No tailored resume for this job yet.'
    : 'No job posting is saved for this application, so there is nothing to score.';
}

export interface CardScore {
  total: number | null;
  caption: string;
}

/** One number only: the frozen estimate once sent, otherwise the newest version's. */
export function scoreOf(view: JobCardView): CardScore {
  const item = view.application;
  if (item.snappedAt) {
    return {
      total: item.estimate,
      caption:
        item.sentResumeVersion === null ? 'When sent · no tailored resume' : `When sent · resume version ${item.sentResumeVersion}`,
    };
  }
  if (view.resume) {
    return { total: view.resume.total, caption: `Resume version ${view.resume.version} · not sent` };
  }
  if (view.resume === null && item.estimate === null) {
    return { total: null, caption: 'No tailored resume yet' };
  }
  return { total: item.estimate, caption: 'Newest resume · not sent' };
}

/** The earliest confirmed "we received your application" email. */
export function receiptOf(mail: ApplicationMail | null | undefined): MailMessage | null {
  const receipts = (mail?.confirmed ?? []).filter((message) => message.category === 'applied');
  return receipts.at(-1) ?? null;
}

export interface CardHeadline {
  label: string;
  tone: StatusTone;
}

export function headlineOf(item: JobApplication, mail: ApplicationMail | null | undefined): CardHeadline {
  if (item.status === 'applied' && receiptOf(mail)) {
    return { label: 'Received', tone: 'waiting' };
  }
  return { label: labelOf(item.status), tone: toneOf(item.status) };
}

export type StepState = 'done' | 'waiting' | 'later';

export interface CardStep {
  key: 'saved' | 'sent' | 'received' | 'reply';
  label: string;
  detail: string;
  state: StepState;
  tone: StatusTone | '';
}

/** Saved, sent, received, reply. Only confirmed email moves an application past saved. */
export function stepsOf(item: JobApplication, mail: ApplicationMail | null | undefined): CardStep[] {
  const sent = item.status !== 'draft';
  return [
    { key: 'saved', label: 'Saved', detail: day(item.createdAt), state: 'done', tone: '' },
    sent
      ? { key: 'sent', label: 'Sent', detail: item.appliedAt ? day(item.appliedAt) : 'Date not saved', state: 'done', tone: '' }
      : { key: 'sent', label: 'Not sent yet', detail: 'Set by an email you confirm', state: 'waiting', tone: '' },
    receivedStep(item, sent, mail),
    replyStep(item, sent),
  ];
}

function receivedStep(item: JobApplication, sent: boolean, mail: ApplicationMail | null | undefined): CardStep {
  const step = { key: 'received' as const, label: 'Received', tone: '' as const };
  const receipt = receiptOf(mail);
  if (receipt) {
    return { ...step, detail: day(receipt.sentAt), state: 'done' };
  }
  if (REPLIES.includes(item.status)) {
    return { ...step, detail: 'Shown by their reply', state: 'done' };
  }
  if (!sent) {
    return { ...step, detail: 'After you send it', state: 'later' };
  }
  return { ...step, detail: mail === undefined ? 'Checking email…' : 'No receipt email yet', state: 'waiting' };
}

function replyStep(item: JobApplication, sent: boolean): CardStep {
  if (REPLIES.includes(item.status) || item.status === 'withdrawn' || item.status === 'no_reply') {
    const at = [...item.events].reverse().find((event) => event.status === item.status)?.createdAt;
    return { key: 'reply', label: statusLabel(item.status), detail: day(at), state: 'done', tone: toneOf(item.status) };
  }
  return sent
    ? { key: 'reply', label: 'Reply', detail: 'Waiting on a reply', state: 'waiting', tone: '' }
    : { key: 'reply', label: 'Reply', detail: 'After they receive it', state: 'later', tone: '' };
}

export interface CardActivity {
  id: string;
  at: string;
  label: string;
  note: string;
  tone: StatusTone;
  /** The confirmed email that set this status, when there is one. */
  from: string;
}

export function activityOf(item: JobApplication, mail: ApplicationMail | null | undefined): CardActivity[] {
  const confirmed = mail?.confirmed ?? [];
  return [...item.events]
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
    .map((event) => {
      const source = event.note
        ? confirmed.find((message) => message.quote === event.note || message.subject === event.note)
        : undefined;
      return {
        id: event.id,
        at: event.createdAt,
        label: event.status === 'draft' ? 'Saved' : statusLabel(event.status),
        note: event.note,
        tone: toneOf(event.status),
        from: source ? `Email from ${senderOf(source)} · ${day(source.sentAt)}` : '',
      };
    });
}

export function senderOf(message: MailMessage): string {
  return message.fromName || message.fromAddress || 'Unknown sender';
}

export function mailLabel(message: MailMessage): string {
  return message.category === 'applied' ? 'Application received' : MAIL_CATEGORY_LABEL[message.category];
}

export function lastActivityOf(item: JobApplication, mail: ApplicationMail | null | undefined): string {
  const times = [
    item.createdAt,
    ...item.events.map((event) => event.createdAt),
    ...(mail?.confirmed ?? []).map((message) => message.sentAt),
  ];
  return times.reduce((latest, at) => (at > latest ? at : latest), '');
}

/** Only web links; anything else from a saved posting is not linked. */
export function webLink(url: string): string {
  try {
    const parsed = new URL(url);
    return parsed.protocol === 'https:' || parsed.protocol === 'http:' ? parsed.href : '';
  } catch {
    return '';
  }
}

export function sourceOf(posting: CardPosting | null | undefined): string {
  if (posting === undefined) {
    return 'Loading…';
  }
  if (posting === null) {
    return 'No saved posting';
  }
  const link = webLink(posting.sourceUrl);
  return link ? `Imported from ${new URL(link).hostname.replace(/^www\./, '')}` : 'Pasted text';
}
