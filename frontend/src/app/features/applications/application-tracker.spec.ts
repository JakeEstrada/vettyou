import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { words } from '../dashboard/dashboard-fixtures';
import { ApplicationTracker } from './application-tracker';

describe('ApplicationTracker', () => {
  it('names the job from the posting, stores company and pay, and does not take a status from a dropdown', async () => {
    await TestBed.configureTestingModule({
      imports: [ApplicationTracker],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(ApplicationTracker);
    fixture.componentRef.setInput('items', [
      {
        id: 'a1',
        postingId: 'p0',
        title: 'Untitled posting',
        company: 'Ensign Services, Inc.',
        location: '',
        pay: '',
        status: 'draft',
        appliedAt: '2026-01-01T00:00:00Z',
        notes: '',
        createdAt: '2026-01-01T00:00:00Z',
        estimate: null,
        sentResumeVersion: null,
        coverLetterId: null,
        snappedAt: null,
        events: [],
      },
    ]);
    fixture.componentRef.setInput('openings', [
      {
        postingId: 'p1',
        title: 'Full Stack Software Engineer (Junior)',
        company: 'Brightline Logistics',
        pay: '$120,000',
        preview: 'Build React screens for logistics operations.',
        createdAt: '2026-11-07T00:00:00Z',
        total: 83,
      },
      {
        postingId: 'p0',
        title: 'Registered Nurse - Medical/Surgical Unit',
        company: 'Ensign Services, Inc.',
        pay: '$38.00 - $45.00 per hour',
        preview: 'We are looking for a nurse to join a medical-surgical unit.',
        createdAt: '2026-01-01T00:00:00Z',
        total: 2,
      },
    ]);
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Registered Nurse - Medical/Surgical Unit');
    expect(text).not.toContain('Untitled posting');
    expect(text).toContain('Ensign Services, Inc.');
    expect(text).toContain('$38.00 - $45.00 per hour');
    expect(text).toContain('Brightline Logistics');
    expect(text).toContain('$120,000');
    expect(text).toContain('Score');
    expect(text).toContain('83/100');
    expect(text).toContain('Vettyou estimate');
    expect(text).toContain('Not sent yet');
    expect(text).toContain('not an employer ATS score');
    expect(fixture.nativeElement.querySelector('select')).toBeNull();
    expect(fixture.nativeElement.querySelector('form')).toBeNull();

    const http = TestBed.inject(HttpTestingController);
    fixture.nativeElement.querySelector('button.open:not(.score)').click();
    const posting = http.expectOne('/api/v1/jobs/p1');
    posting.flush({
      id: 'p1',
      title: 'Full Stack Software Engineer (Junior)',
      company: 'Brightline Logistics',
      pay: '$120,000',
      preview: 'Build React screens for logistics operations.',
      status: 'ready',
      createdAt: '2026-11-07T00:00:00Z',
      reader: 'rules',
      matcher: 'rules',
      matchedAt: null,
      evidenceChanged: false,
      error: '',
      body: '# Full Stack Software Engineer (Junior)\n\nBuild React screens for logistics operations.\n\nRequirements:\n- React',
      requirements: [],
      score: {
        total: 83,
        unrounded: 83,
        totalIfConfirmed: 83,
        unroundedIfConfirmed: 83,
        factors: [
          {
            key: 'required',
            label: 'Required qualifications',
            weight: 50,
            activeWeight: 50,
            activeWeightIfConfirmed: 50,
            value: 1,
            valueIfConfirmed: 1,
            how: 'All required items are shown.',
          },
        ],
        formula: 'rounded to 83.',
        formulaIfConfirmed: 'rounded to 83.',
        toConfirm: 0,
        toAnswer: 0,
        readiness: { value: 1, checks: [] },
        label: 'Vettyou estimate',
        note: 'Not an employer ATS score.',
      },
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Build React screens for logistics operations.');
    expect(fixture.nativeElement.querySelector('.posting h3')?.textContent).toContain(
      'Full Stack Software Engineer (Junior)',
    );

    const score = fixture.nativeElement.querySelector('a.score') as HTMLAnchorElement;
    expect(score.getAttribute('href')).toBe('/jobs/p1');
    expect(score.textContent).toContain('83/100');

    fixture.componentInstance.track({
      postingId: 'p1',
      title: 'Full Stack Software Engineer (Junior)',
      company: 'Brightline Logistics',
      pay: '$120,000',
      preview: 'Build React screens for logistics operations.',
      createdAt: '2026-11-07T00:00:00Z',
      total: 83,
    });
    const created = http.expectOne('/api/v1/applications');
    expect(created.request.body.title).toBe('Full Stack Software Engineer (Junior)');
    expect(created.request.body.company).toBe('Brightline Logistics');
    expect(created.request.body.pay).toBe('$120,000');
    expect(created.request.body.postingId).toBe('p1');
    created.flush({
      id: 'a2',
      postingId: 'p1',
      title: 'Full Stack Software Engineer (Junior)',
      company: 'Brightline Logistics',
      location: '',
      pay: '$120,000',
      status: 'draft',
      appliedAt: null,
      notes: '',
      createdAt: '2026-11-08T00:00:00Z',
      estimate: 83,
      sentResumeVersion: null,
      coverLetterId: null,
      snappedAt: null,
      events: [],
    });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.componentInstance.rows()[0].title).toBe('Full Stack Software Engineer (Junior)');
    expect(fixture.componentInstance.rows()[0].pay).toBe('$120,000');
    http.verify();
  });

  it('imports a history file as tracked jobs with pay and posting', async () => {
    await TestBed.configureTestingModule({
      imports: [ApplicationTracker],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(ApplicationTracker);
    fixture.componentRef.setInput('items', []);
    fixture.componentRef.setInput('openings', []);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Import job history');
    expect(fixture.nativeElement.textContent).toContain('does not change your profile');

    const file = new File(
      [
        JSON.stringify({
          jobs: [
            {
              company: 'L3Harris Technologies',
              job_title: 'Specialist Software Engineer',
              salary_min: 97000,
              salary_max: 180000,
              salary_unit: 'year',
            },
          ],
        }),
      ],
      'job_postings_history.json',
      { type: 'application/json' },
    );
    await fixture.componentInstance.importFile({
      target: { files: [file], value: '' },
    } as unknown as Event);
    await fixture.whenStable();

    const http = TestBed.inject(HttpTestingController);
    const sent = http.expectOne('/api/v1/applications/history');
    expect(sent.request.body.jobs[0].jobTitle).toBe('Specialist Software Engineer');
    expect(sent.request.body.jobs[0].salaryMin).toBe(97000);
    sent.flush({
      imported: 1,
      skipped: 0,
      applications: [
        {
          id: 'h1',
          postingId: 'hp1',
          title: 'Specialist Software Engineer',
          company: 'L3Harris Technologies',
          location: 'Anaheim, CA',
          pay: '$97,000 – $180,000',
          status: 'draft',
          appliedAt: null,
          notes: 'Saved from history.',
          createdAt: '2026-11-08T00:00:00Z',
          estimate: null,
          sentResumeVersion: null,
          coverLetterId: null,
          snappedAt: null,
          events: [],
        },
      ],
    });
    await fixture.whenStable();
    fixture.detectChanges();
    http.expectOne('/api/v1/jobs/hp1').flush({
      id: 'hp1',
      title: 'Specialist Software Engineer',
      company: 'L3Harris Technologies',
      pay: '$97,000 – $180,000',
      preview: 'Preferred additional skills.',
      status: 'ready',
      createdAt: '2026-11-08T00:00:00Z',
      reader: 'history',
      matcher: '',
      matchedAt: null,
      evidenceChanged: false,
      error: '',
      body: '# Specialist Software Engineer\n\nPreferred additional skills.',
      requirements: [],
      score: {
        total: null,
        unrounded: null,
        totalIfConfirmed: null,
        unroundedIfConfirmed: null,
        factors: [],
        formula: '',
        formulaIfConfirmed: '',
        toConfirm: 0,
        toAnswer: 0,
        readiness: { value: 0, checks: [] },
        label: 'Vettyou estimate',
        note: 'Not an employer ATS score.',
      },
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Specialist Software Engineer');
    expect(fixture.nativeElement.textContent).toContain('L3Harris Technologies');
    expect(fixture.nativeElement.textContent).toContain('$97,000 – $180,000');
    expect(fixture.nativeElement.textContent).toContain('Imported 1 job.');
    expect(fixture.nativeElement.textContent).toContain('Not sent yet');
    http.verify();
  });

  it('opens the job card from the title, ties the email to it, and saves notes without changing the status', async () => {
    await TestBed.configureTestingModule({
      imports: [ApplicationTracker],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(ApplicationTracker);
    const item = {
      id: 'w1',
      postingId: null,
      title: 'Welder',
      company: 'Harbor Fabrication',
      location: 'Long Beach, CA',
      pay: '$32 per hour',
      status: 'moving_forward' as const,
      appliedAt: '2026-11-02T16:00:00Z',
      notes: 'Bring the weld test certificate.',
      createdAt: '2026-11-01T16:00:00Z',
      estimate: 71,
      sentResumeVersion: 2,
      coverLetterId: 'c1',
      snappedAt: '2026-11-02T16:01:00Z',
      events: [
        { id: 'e1', status: 'applied' as const, note: '', createdAt: '2026-11-02T16:00:00Z' },
        { id: 'e2', status: 'moving_forward' as const, note: 'Shop lead asked for a weld test.', createdAt: '2026-11-06T16:00:00Z' },
      ],
    };
    fixture.componentRef.setInput('items', [item]);
    fixture.componentRef.setInput('openings', []);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(Array.from(el.querySelectorAll('.actions button')).map((button) => button.textContent?.trim())).toEqual([
      'Delete',
    ]);
    const open = el.querySelector<HTMLButtonElement>('button.ticket')!;
    expect(open.getAttribute('aria-haspopup')).toBe('dialog');
    open.focus();
    open.click();
    fixture.detectChanges();

    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/applications/w1/mail').flush({
      confirmed: [
        {
          id: 'm1',
          sentAt: '2026-11-06T15:00:00Z',
          fromName: 'Harbor Fabrication',
          fromAddress: 'shop@harbor.example',
          subject: 'Weld test',
          snippet: 'Shop lead asked for a weld test.',
          quote: 'Shop lead asked for a weld test.',
          folder: 'INBOX',
          section: 'wins',
          category: 'moving_forward',
          reviewState: 'accepted',
          proposedApplicationId: 'w1',
          proposedTitle: 'Welder',
          proposedCompany: 'Harbor Fabrication',
        },
      ],
      waiting: [],
    });
    await fixture.whenStable();
    fixture.detectChanges();

    const dialog = el.querySelector('dialog') as HTMLDialogElement;
    expect(dialog.hasAttribute('open')).toBe(true);
    const card = dialog.querySelector('app-job-card') as HTMLElement;
    expect(card.querySelector('h2')?.textContent).toContain('Welder');
    expect(card.querySelector('.pill')?.textContent).toContain('Moving forward');
    expect(card.querySelector('.score')?.textContent).toContain('71');
    expect(card.querySelector('.score')?.textContent).toContain('When sent · resume version 2');
    expect(card.querySelector('.score')?.textContent).toContain('Not an employer ATS score');
    const steps = Array.from(card.querySelectorAll('.steps li')).map(words);
    expect(steps).toEqual([
      'Saved Nov 1, 2026',
      'Sent Nov 2, 2026',
      'Received Shown by their reply',
      'Moving forward Nov 6, 2026',
    ]);
    expect(card.textContent).toContain('Email from Harbor Fabrication · Nov 6, 2026');
    expect(card.textContent).toContain('No saved posting');
    expect(el.querySelector('select')).toBeNull();
    expect(fixture.componentInstance.card()).toBe('w1');

    const notesTab = Array.from(card.querySelectorAll<HTMLButtonElement>('[role="tab"]')).find(
      (tab) => tab.textContent?.trim() === 'Notes',
    )!;
    notesTab.click();
    fixture.detectChanges();
    const box = card.querySelector('textarea') as HTMLTextAreaElement;
    expect(box.value).toBe('Bring the weld test certificate.');
    expect(card.querySelector(`label[for="${box.id}"]`)).not.toBeNull();
    box.value = 'Weld test Friday at 9. Bring the certificate.';
    box.dispatchEvent(new Event('input'));
    card.querySelector('form')!.dispatchEvent(new Event('submit'));

    const saved = http.expectOne('/api/v1/applications/w1');
    expect(saved.request.method).toBe('PUT');
    expect(saved.request.body).toEqual({
      title: 'Welder',
      company: 'Harbor Fabrication',
      location: 'Long Beach, CA',
      pay: '$32 per hour',
      status: 'moving_forward',
      postingId: null,
      appliedAt: '2026-11-02T16:00:00Z',
      notes: 'Weld test Friday at 9. Bring the certificate.',
      coverLetterId: 'c1',
    });
    saved.flush({ ...item, notes: 'Weld test Friday at 9. Bring the certificate.' });
    fixture.detectChanges();
    expect(card.textContent).toContain('Notes saved.');
    expect(fixture.componentInstance.shown()[0].notes).toBe('Weld test Friday at 9. Bring the certificate.');
    expect(fixture.componentInstance.shown()[0].status).toBe('moving_forward');

    const edited = card.querySelector('textarea') as HTMLTextAreaElement;
    edited.value = 'Weld test moved to Monday.';
    edited.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(card.textContent).not.toContain('Notes saved.');

    card.querySelector('form')!.dispatchEvent(new Event('submit'));
    const inFlight = http.expectOne('/api/v1/applications/w1');
    edited.value = 'Weld test moved to Monday. Bring boots.';
    edited.dispatchEvent(new Event('input'));
    inFlight.flush({ ...item, notes: 'Weld test moved to Monday.' });
    fixture.detectChanges();
    expect(card.textContent).not.toContain('Notes saved.');

    Array.from(dialog.querySelectorAll<HTMLButtonElement>('button')).find((button) => button.textContent?.trim() === 'Close')!.click();
    fixture.detectChanges();
    expect(el.querySelector('dialog')).toBeNull();
    expect(fixture.componentInstance.card()).toBe('');
    expect(document.activeElement).toBe(el.querySelector('button.ticket'));
    http.verify();
  });

  it('shows three tickets a column, newest first, and opens the rest on request', async () => {
    await TestBed.configureTestingModule({
      imports: [ApplicationTracker],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(ApplicationTracker);
    const sent = [1, 2, 3, 4, 5].map((day) => ({
      id: `n${day}`,
      postingId: null,
      title: `Nurse ${day}`,
      company: 'County Clinic',
      location: '',
      pay: '',
      status: 'applied' as const,
      appliedAt: `2026-11-0${day}T16:00:00Z`,
      notes: '',
      createdAt: `2026-11-0${day}T16:00:00Z`,
      estimate: 60 + day,
      sentResumeVersion: 1,
      coverLetterId: null,
      snappedAt: `2026-11-0${day}T16:01:00Z`,
      events: [],
    }));
    fixture.componentRef.setInput('items', sent);
    fixture.componentRef.setInput('openings', []);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const column = () => el.querySelector('[data-column="sent"]') as HTMLElement;
    const titles = () => Array.from(column().querySelectorAll('.ticket .title')).map((title) => title.textContent?.trim());
    expect(el.querySelectorAll('.board .column').length).toBe(3);
    expect(column().querySelector('.count')?.textContent).toBe('5');
    expect(el.querySelector('[data-column="forward"] .empty')?.textContent).toContain('None yet');
    expect(el.querySelector('[data-column="rejected"] .empty')?.textContent).toContain('None yet');
    expect(titles()).toEqual(['Nurse 5', 'Nurse 4', 'Nurse 3']);
    const more = column().querySelector('button.more') as HTMLButtonElement;
    expect(more.textContent?.trim()).toBe('and 2 more');
    expect(more.getAttribute('aria-expanded')).toBe('false');

    more.click();
    fixture.detectChanges();
    expect(titles()).toEqual(['Nurse 5', 'Nurse 4', 'Nurse 3', 'Nurse 2', 'Nurse 1']);
    expect(column().querySelector('button.more')?.textContent?.trim()).toBe('Show fewer');
  });

  it('keeps the saved estimate after a later posting score', async () => {
    await TestBed.configureTestingModule({
      imports: [ApplicationTracker],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(ApplicationTracker);
    fixture.componentRef.setInput('items', [
      {
        id: 'a9',
        postingId: 'p9',
        title: 'Nurse',
        company: 'County Clinic',
        location: '',
        pay: '',
        status: 'applied',
        appliedAt: '2026-12-14T16:00:00Z',
        notes: '',
        createdAt: '2026-12-14T16:00:00Z',
        estimate: 64,
        sentResumeVersion: 1,
        coverLetterId: null,
        snappedAt: '2026-12-14T16:01:00Z',
        events: [],
      },
    ]);
    fixture.componentRef.setInput('openings', [
      {
        postingId: 'p9',
        title: 'Nurse',
        company: 'County Clinic',
        pay: '',
        preview: 'Provide wound care.',
        createdAt: '2026-12-14T15:00:00Z',
        total: 90,
      },
    ]);
    fixture.detectChanges();
    expect(fixture.componentInstance.rows()[0].estimate).toBe(64);
    expect(fixture.componentInstance.scoreOf(fixture.componentInstance.rows()[0])).toBe(64);
    expect(fixture.nativeElement.textContent).toContain('64/100');
    expect(fixture.nativeElement.textContent).not.toContain('90/100');
  });
});
