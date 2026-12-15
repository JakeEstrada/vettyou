import { JobApplication } from '../../../core/api/applications-api';
import { RequirementMatch } from '../../../core/api/job-posting-api';
import { ApplicationMail, MailMessage } from '../../../core/api/mail-api';
import { TailoredResume, TailoredResumeSummary } from '../../../core/api/tailored-resume-api';
import {
  activityOf,
  groupsOf,
  headlineOf,
  pickVersion,
  receiptOf,
  resumeOf,
  scoreOf,
  sourceOf,
  stepsOf,
  webLink,
} from './job-card-data';

function job(overrides: Partial<JobApplication>): JobApplication {
  return {
    id: 'a1',
    postingId: 'p1',
    title: 'Charge Nurse',
    company: 'County Hospital',
    location: '',
    pay: '',
    status: 'draft',
    appliedAt: null,
    notes: '',
    createdAt: '2026-11-01T16:00:00Z',
    estimate: null,
    sentResumeVersion: null,
    coverLetterId: null,
    snappedAt: null,
    events: [],
    ...overrides,
  };
}

function message(id: string, category: MailMessage['category'], sentAt: string, quote = ''): MailMessage {
  return {
    id,
    sentAt,
    fromName: 'Recruiting',
    fromAddress: 'jobs@hospital.example',
    subject: 'Your application',
    snippet: '',
    quote,
    folder: 'INBOX',
    section: 'received',
    category,
    reviewState: 'accepted',
    proposedApplicationId: 'a1',
    proposedTitle: 'Charge Nurse',
    proposedCompany: 'County Hospital',
  };
}

function summary(version: number, total: number): TailoredResumeSummary {
  return {
    id: `r${version}`,
    version,
    createdAt: `2026-11-0${version}T16:00:00Z`,
    total,
    origin: 'standard',
    tailorRunId: null,
    draftVersion: null,
  };
}

function requirement(id: string, status: RequirementMatch['status'], excerpt: string, note = ''): RequirementMatch {
  return {
    id,
    skill: id,
    kind: 'qualification',
    importance: 'required',
    group: 'required',
    category: '',
    quote: id,
    logic: 'all',
    status,
    note,
    answer: null,
    answeredAt: null,
    canMarkMet: false,
    weight: 1,
    credit: null,
    creditIfConfirmed: null,
    strength: null,
    parts: [
      {
        text: id,
        concept: id,
        support: '',
        status: 'direct',
        reason: '',
        weight: null,
        sharedBy: 1,
        evidence: excerpt
          ? [{ kind: 'job', id: 'j1', label: 'Job', excerpt, line: excerpt, confirmed: true }]
          : [],
      },
    ],
  };
}

const none: ApplicationMail = { confirmed: [], waiting: [] };

describe('job card data', () => {
  it('says a draft is not sent yet and only confirmed email moves it on', () => {
    const draft = job({});
    expect(headlineOf(draft, none)).toEqual({ label: 'Not sent yet', tone: 'other' });
    expect(stepsOf(draft, none).map((step) => [step.label, step.state])).toEqual([
      ['Saved', 'done'],
      ['Not sent yet', 'waiting'],
      ['Received', 'later'],
      ['Reply', 'later'],
    ]);
  });

  it('marks an application received from the earliest confirmed receipt email', () => {
    const sent = job({ status: 'applied', appliedAt: '2026-11-02T16:00:00Z' });
    expect(headlineOf(sent, none).label).toBe('Applied');
    expect(stepsOf(sent, none)[2]).toMatchObject({ label: 'Received', detail: 'No receipt email yet', state: 'waiting' });
    expect(stepsOf(sent, undefined)[2].detail).toBe('Checking email…');

    const mail: ApplicationMail = {
      confirmed: [message('m2', 'applied', '2026-11-04T16:00:00Z'), message('m1', 'applied', '2026-11-03T16:00:00Z')],
      waiting: [message('m3', 'interview', '2026-11-05T16:00:00Z')],
    };
    expect(receiptOf(mail)?.id).toBe('m1');
    expect(headlineOf(sent, mail)).toEqual({ label: 'Received', tone: 'waiting' });
    expect(stepsOf(sent, mail).map((step) => step.detail)).toEqual([
      'Nov 1, 2026',
      'Nov 2, 2026',
      'Nov 3, 2026',
      'Waiting on a reply',
    ]);
  });

  it('counts a reply as proof the employer received it', () => {
    const welder = job({
      title: 'Pipe Welder',
      status: 'rejected',
      appliedAt: '2026-11-02T16:00:00Z',
      events: [
        { id: 'e1', status: 'applied', note: '', createdAt: '2026-11-02T16:00:00Z' },
        { id: 'e2', status: 'rejected', note: 'We chose another candidate.', createdAt: '2026-11-09T16:00:00Z' },
      ],
    });
    const steps = stepsOf(welder, none);
    expect(steps[2]).toMatchObject({ detail: 'Shown by their reply', state: 'done' });
    expect(steps[3]).toMatchObject({ label: 'Rejected', detail: 'Nov 9, 2026', tone: 'rejected' });
    expect(headlineOf(welder, none)).toEqual({ label: 'Rejected', tone: 'rejected' });
  });

  it('shows one score: the frozen estimate once sent, otherwise the newest version', () => {
    const frozen = job({ status: 'applied', estimate: 64, sentResumeVersion: 1, snappedAt: '2026-11-02T16:00:00Z' });
    expect(scoreOf({ application: frozen })).toEqual({ total: 64, caption: 'When sent · resume version 1' });

    const unsent = job({ estimate: 70 });
    expect(scoreOf({ application: unsent })).toEqual({ total: 70, caption: 'Newest resume · not sent' });
    expect(scoreOf({ application: job({}), resume: null })).toEqual({ total: null, caption: 'No tailored resume yet' });
  });

  it('picks the sent version over a newer one and keeps its frozen estimate', () => {
    const teacher = job({
      title: 'Science Teacher',
      status: 'applied',
      estimate: 64,
      sentResumeVersion: 1,
      snappedAt: '2026-11-02T16:00:00Z',
    });
    const versions = [summary(3, 81), summary(2, 75), summary(1, 64)];
    expect(pickVersion(teacher, versions)?.id).toBe('r1');
    expect(pickVersion(job({}), versions)?.id).toBe('r3');
    expect(pickVersion(job({ sentResumeVersion: 4 }), versions)).toBeNull();

    const full = {
      id: 'r1',
      version: 1,
      createdAt: '2026-11-01T16:00:00Z',
      score: { total: 66, formula: '3 of 4 shown.' },
      requirements: [
        requirement('Lab safety', 'direct', 'Ran the chemistry lab safety drills.'),
        requirement('State license', 'unconfirmed', '', 'Confirm your license.'),
        requirement('Coaching', 'not_shown', ''),
        requirement('Lesson plans', 'partial', 'Wrote unit plans.'),
      ],
      checks: [{ key: 'text', label: 'Text can be read', passed: true, detail: '' }],
      plainText: 'Science Teacher',
      pages: 1,
    } as unknown as TailoredResume;
    const card = resumeOf(teacher, versions, full);
    expect(card.total).toBe(64);
    expect(card.sent).toBe(true);
    expect(card.versions.map((version) => version.sent)).toEqual([false, false, true]);
    expect(card.requirements.map((item) => item.shows)).toEqual([
      'Ran the chemistry lab safety drills.',
      'Confirm your license.',
      '',
      'Wrote unit plans.',
    ]);
    expect(groupsOf(card.requirements).map((group) => [group.label, group.items.length])).toEqual([
      ['Shown', 1],
      ['Partial', 1],
      ['Needs you', 1],
      ['Missing', 1],
    ]);
  });

  it('ties a status change to the confirmed email that set it', () => {
    const nurse = job({
      status: 'interview',
      events: [
        { id: 'e1', status: 'draft', note: '', createdAt: '2026-11-01T16:00:00Z' },
        { id: 'e2', status: 'interview', note: 'Can you meet the unit manager Tuesday?', createdAt: '2026-11-08T16:00:00Z' },
      ],
    });
    const mail = { confirmed: [message('m1', 'interview', '2026-11-07T16:00:00Z', 'Can you meet the unit manager Tuesday?')], waiting: [] };
    const activity = activityOf(nurse, mail);
    expect(activity.map((entry) => entry.label)).toEqual(['Interview', 'Saved']);
    expect(activity[0].from).toBe('Email from Recruiting · Nov 7, 2026');
    expect(activity[1].from).toBe('');
  });

  it('links only web addresses from a saved posting', () => {
    expect(webLink('https://jobs.example/nurse')).toBe('https://jobs.example/nurse');
    expect(webLink('javascript:alert(1)')).toBe('');
    expect(webLink('not a link')).toBe('');
    expect(sourceOf({ body: '', sourceUrl: 'https://www.boards.example/jobs/1' })).toBe('Imported from boards.example');
    expect(sourceOf({ body: '', sourceUrl: '' })).toBe('Pasted text');
    expect(sourceOf(null)).toBe('No saved posting');
  });
});
