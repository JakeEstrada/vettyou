import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { JobApplication } from '../../../core/api/applications-api';
import { words } from '../../dashboard/dashboard-fixtures';
import { JobCardDialog } from './job-card-dialog';

const TEACHER: JobApplication = {
  id: 't1',
  postingId: 'p1',
  title: 'Science Teacher',
  company: 'Unified School District',
  location: 'Riverside, CA',
  pay: '$68,000 – $92,000',
  status: 'applied',
  appliedAt: '2026-11-18T16:00:00Z',
  notes: '',
  createdAt: '2026-11-16T16:00:00Z',
  estimate: 64,
  sentResumeVersion: 1,
  coverLetterId: null,
  snappedAt: '2026-11-18T16:01:00Z',
  events: [{ id: 'e1', status: 'applied', note: 'Thank you for applying.', createdAt: '2026-11-18T16:00:00Z' }],
};

const RESUME_V1 = {
  id: 'r1',
  postingId: 'p1',
  version: 1,
  createdAt: '2026-11-17T16:00:00Z',
  score: { total: 64, formula: '2 shown, 1 partial of 4 requirements is 64.' },
  requirements: [
    {
      id: 'q1',
      skill: 'Single-subject science credential',
      quote: 'Single-subject science credential',
      status: 'direct',
      note: '',
      parts: [{ evidence: [{ excerpt: 'Holds a single-subject science credential.' }] }],
    },
    { id: 'q2', skill: 'Coaching', quote: 'Coaching', status: 'not_shown', note: '', parts: [] },
  ],
  checks: [
    { key: 'text', label: 'Text can be read', passed: true, detail: '' },
    { key: 'pages', label: 'Fits on one page', passed: false, detail: 'It runs to two pages.' },
  ],
  plainText: 'Science Teacher\nUnified School District',
  pages: 2,
};

async function open(item: JobApplication = TEACHER) {
  await TestBed.configureTestingModule({
    imports: [JobCardDialog],
    providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
  }).compileComponents();
  const fixture = TestBed.createComponent(JobCardDialog);
  fixture.componentRef.setInput('application', item);
  fixture.detectChanges();
  await fixture.whenStable();
  const http = TestBed.inject(HttpTestingController);
  const el = fixture.nativeElement as HTMLElement;
  const tab = (label: string) => {
    Array.from(el.querySelectorAll<HTMLButtonElement>('[role="tab"]'))
      .find((button) => words(button).startsWith(label))!
      .click();
    fixture.detectChanges();
    return words(el.querySelector('[role="tabpanel"]'));
  };
  return { fixture, http, el, tab };
}

describe('JobCardDialog', () => {
  it('loads the sent resume version, the posting, and the email tied to this job', async () => {
    const { fixture, http, el, tab } = await open();
    expect(el.querySelector('dialog')?.hasAttribute('open')).toBe(true);
    expect(words(el.querySelector('.steps'))).toContain('Received Checking email…');

    http.expectOne('/api/v1/applications/t1/mail').flush({
      confirmed: [
        {
          id: 'm1',
          sentAt: '2026-11-18T15:00:00Z',
          fromName: 'District HR',
          fromAddress: 'hr@district.example',
          subject: 'Application received',
          snippet: 'Thank you for applying.',
          quote: 'Thank you for applying.',
          folder: 'INBOX',
          section: 'received',
          category: 'applied',
          reviewState: 'accepted',
          proposedApplicationId: 't1',
          proposedTitle: 'Science Teacher',
          proposedCompany: 'Unified School District',
        },
      ],
      waiting: [
        {
          id: 'm2',
          sentAt: '2026-11-25T15:00:00Z',
          fromName: 'District HR',
          fromAddress: 'hr@district.example',
          subject: 'Interview times',
          snippet: 'Could you interview with the principal next week?',
          quote: '',
          folder: 'INBOX',
          section: 'wins',
          category: 'interview',
          reviewState: 'pending',
          proposedApplicationId: 't1',
          proposedTitle: 'Science Teacher',
          proposedCompany: 'Unified School District',
        },
      ],
    });
    http.expectOne('/api/v1/jobs/p1/resumes').flush([
      { id: 'r2', version: 2, createdAt: '2026-11-20T16:00:00Z', total: 79, origin: 'standard', tailorRunId: null, draftVersion: null },
      { id: 'r1', version: 1, createdAt: '2026-11-17T16:00:00Z', total: 64, origin: 'standard', tailorRunId: null, draftVersion: null },
    ]);
    http.expectOne('/api/v1/jobs/p1/resumes/r1').flush(RESUME_V1);
    http.expectOne('/api/v1/jobs/p1').flush({
      id: 'p1',
      body: '# Science Teacher\n\nWhat we look for:\n- Single-subject science credential\n- Coaching',
      sourceUrl: 'https://careers.district.example/science-teacher',
    });
    fixture.detectChanges();

    expect(words(el.querySelector('h2'))).toBe('Science Teacher');
    expect(words(el.querySelector('.pill'))).toBe('Received');
    expect(words(el.querySelector('.score'))).toContain('64 /100 When sent · resume version 1');
    expect(words(el.querySelector('.score'))).not.toContain('79');
    expect(words(el.querySelector('.steps'))).toContain('Received Nov 18, 2026');
    const original = el.querySelector<HTMLAnchorElement>('.who a[target="_blank"]')!;
    expect(original.getAttribute('href')).toBe('https://careers.district.example/science-teacher');
    expect(original.getAttribute('rel')).toBe('noopener noreferrer');
    expect(words(el.querySelector('.facts'))).toContain('Imported from careers.district.example');

    const breakdown = tab('ATS breakdown');
    expect(breakdown).toContain('Shown 1 Single-subject science credential Holds a single-subject science credential.');
    expect(breakdown).toContain('Missing 1 Coaching');
    expect(breakdown).toContain('Readability checks 1 of 2 passed');
    expect(breakdown).toContain('It runs to two pages.');
    expect(breakdown).toContain('not an employer ATS score');

    const resume = tab('Tailored resume');
    expect(resume).toContain('Version 1 · built Nov 17, 2026 · 2 pages');
    expect(resume).toContain('This is the version you sent.');
    expect(resume).toContain('Version 2 79/100 Nov 20, 2026 Version 1 64/100 Nov 17, 2026 Sent');
    expect(el.querySelector('[role="tabpanel"] img')?.getAttribute('src')).toBe('/api/v1/jobs/p1/resumes/r1/preview.png');

    expect(tab('Job posting')).toContain('What we look for Single-subject science credential Coaching');

    const mail = tab('Email');
    expect(mail).toContain('Confirmed for this job 1 Application received District HR hr@district.example Nov 18, 2026');
    expect(mail).toContain('Waiting for you to confirm 1');
    expect(mail).toContain('They change nothing until you confirm them.');
    expect(el.querySelector('[role="tabpanel"] a[href="/#email"]')?.textContent).toBe('Confirm under Email');
    http.verify();
  });

  it('says what failed to load and still shows the rest of the card', async () => {
    const welder: JobApplication = {
      ...TEACHER,
      id: 'w1',
      postingId: 'p9',
      title: 'Pipe Welder',
      company: 'Gulf Fabrication',
      status: 'draft',
      appliedAt: null,
      estimate: null,
      sentResumeVersion: null,
      snappedAt: null,
      events: [],
    };
    const { fixture, http, el, tab } = await open(welder);
    http.expectOne('/api/v1/applications/w1/mail').flush({ message: 'Try again.' }, { status: 500, statusText: 'Error' });
    http.expectOne('/api/v1/jobs/p9/resumes').flush([]);
    http.expectOne('/api/v1/jobs/p9').flush({ message: 'Not found.' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    expect(words(el.querySelector('.pill'))).toBe('Not sent yet');
    expect(words(el.querySelector('.score'))).toContain('No tailored resume yet');
    expect(tab('ATS breakdown')).toContain('No tailored resume for this job yet.');
    expect(tab('Job posting')).toContain('Could not load the posting.');
    expect(tab('Email')).toContain('Could not load email for this job.');
    http.verify();
  });

  it('closes from the button, Escape, and a click outside, but not a click inside', async () => {
    const { fixture, http, el } = await open({ ...TEACHER, postingId: null });
    http.expectOne('/api/v1/applications/t1/mail').flush({ confirmed: [], waiting: [] });
    fixture.detectChanges();
    let closed = 0;
    fixture.componentInstance.closed.subscribe(() => closed++);
    const dialog = el.querySelector('dialog')!;

    const inside = el.querySelector('.panel')!;
    inside.dispatchEvent(new MouseEvent('mousedown', { bubbles: true }));
    inside.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    expect(closed).toBe(0);

    dialog.dispatchEvent(new MouseEvent('mousedown', { bubbles: true }));
    dialog.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    expect(closed).toBe(1);

    const escape = new Event('cancel', { cancelable: true });
    dialog.dispatchEvent(escape);
    expect(escape.defaultPrevented).toBe(true);
    expect(closed).toBe(2);

    el.querySelector<HTMLButtonElement>('.bar .close')!.click();
    expect(closed).toBe(3);
    expect(words(el.querySelector('.facts'))).toContain('Posting No saved posting');
    http.verify();
  });
});
