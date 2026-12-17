import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';

import { ApplicationPackage } from '../../core/api/application-package-api';
import { MatchScore } from '../../core/api/job-posting-api';
import { TailorRun } from '../../core/api/tailor-api';
import { PackagePage } from './package-page';

function score(total: number | null, note: string): MatchScore {
  return {
    total,
    unrounded: total,
    totalIfConfirmed: total,
    unroundedIfConfirmed: total,
    factors: [],
    formula: `Required 50 x 0.8 = ${total}`,
    formulaIfConfirmed: '',
    toConfirm: 0,
    toAnswer: 0,
    readiness: { value: 1, checks: [] },
    label: 'Vettyou estimate',
    note,
  };
}

function pkg(overrides: Partial<ApplicationPackage> = {}): ApplicationPackage {
  return {
    postingId: 'jp1',
    title: 'Registered Nurse',
    company: 'Harbor Hospital',
    pay: '',
    status: 'ready',
    error: '',
    reader: 'rules',
    matcher: 'rules',
    source: {
      sourceUrl: 'https://jobs.example.org/harbor/rn-77',
      provider: 'employer',
      externalJobId: '',
      postingVersion: 1,
      retrievalMethod: 'paste',
      contentHash: 'abc',
    },
    qualification: {
      name: 'Qualification match',
      total: 71,
      explanation: 'How much of this posting your confirmed evidence shows.',
      score: score(71, 'Not an employer ATS score.'),
      version: null,
      origin: null,
    },
    coverage: {
      name: 'Resume coverage',
      total: 58,
      explanation: 'How much of the posting this resume version prints.',
      score: score(58, 'Not an employer ATS score.'),
      version: 1,
      origin: 'standard',
    },
    readability: {
      passed: 5,
      total: 8,
      pages: 1,
      checks: [{ key: 'phone', label: 'Phone is on it', passed: false, detail: 'Add a phone number.' }],
      explanation: 'It is a check of the file, not a match score.',
      version: 1,
    },
    versions: [
      { id: 'rv1', version: 1, origin: 'standard', createdAt: '2026-12-14T16:00:00Z', coverage: 58, sent: false },
    ],
    selectedResumeId: 'rv1',
    missing: [
      {
        requirement: 'Medication administration',
        part: '',
        group: 'required',
        status: 'not_shown',
        reason: 'None of your saved lines show this.',
      },
    ],
    unconfirmedMatches: 0,
    interview: { open: 1, answered: 0, dismissed: 0, waiting: 0, approved: 0, rejected: 0 },
    evidenceChanged: false,
    staleReasons: [],
    canRegenerate: false,
    aiAvailable: false,
    aiRun: null,
    application: {
      id: 'app1',
      status: 'draft',
      snappedAt: null,
      sentResumeId: null,
      sentResumeVersion: null,
      sentScore: null,
    },
    coverLetter: null,
    aiUsage: null,
    documents: [
      { file: 'Resume.pdf', url: '/api/v1/jobs/jp1/resumes/rv1/resume.pdf', ready: true, note: '' },
      { file: 'Job.md', url: '/api/v1/jobs/jp1/structured.md', ready: true, note: '' },
      { file: 'Application package (ZIP)', url: '/api/v1/jobs/jp1/package.zip?resume=rv1', ready: true, note: '' },
    ],
    note: 'These are Vettyou estimates. They are not before-and-after numbers.',
    ...overrides,
  };
}

const readyRun: TailorRun = {
  id: 'run1',
  postingId: 'jp1',
  status: 'ready',
  error: '',
  matches: [],
  records: null,
  drafts: [
    {
      version: 1,
      origin: 'writer',
      bullets: [],
      findings: [],
      records: null,
      draft: null,
      createdAt: '2026-12-14T16:00:00Z',
    },
    {
      version: 2,
      origin: 'reviser',
      bullets: [],
      findings: [],
      records: null,
      draft: null,
      createdAt: '2026-12-14T16:01:00Z',
    },
  ],
  createdAt: '2026-12-14T16:00:00Z',
  updatedAt: '2026-12-14T16:01:00Z',
};

describe('PackagePage', () => {
  afterEach(() => vi.useRealTimers());

  async function setup(query: Record<string, string> = {}) {
    vi.useFakeTimers();
    await TestBed.configureTestingModule({
      imports: [PackagePage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: { paramMap: convertToParamMap({ id: 'jp1' }), queryParamMap: convertToParamMap(query) },
          },
        },
      ],
    }).compileComponents();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(PackagePage);
    return { fixture, http: TestBed.inject(HttpTestingController), navigate };
  }

  function text(fixture: { nativeElement: HTMLElement }): string {
    return fixture.nativeElement.textContent ?? '';
  }

  it('keeps qualification, coverage, and readability apart and offers every file', async () => {
    const { fixture, http } = await setup();
    http.expectOne('/api/v1/jobs/jp1/package').flush(pkg());
    fixture.detectChanges();

    const page = text(fixture);
    expect(page).toContain('Qualification match');
    expect(page).toContain('71');
    expect(page).toContain('Resume coverage');
    expect(page).toContain('58');
    expect(page).toContain('PDF readability');
    expect(page).toContain('5 of 8');
    expect(page).toContain('not before-and-after');
    expect(page).not.toContain('ATS score:');
    expect(page).toContain('Medication administration');
    expect(page).toContain('Vettyou never marks it for you');
    const zip = fixture.nativeElement.querySelector('a[href="/api/v1/jobs/jp1/package.zip?resume=rv1"]');
    expect(zip?.textContent).toContain('ZIP');
    const ai = fixture.nativeElement.querySelector('input[type="radio"][value="ai"]') as HTMLInputElement;
    expect(ai.disabled).toBe(true);
    expect(page).toContain('Not configured on this server');
    http.verify();
  });

  it('shows the saved line, version, and status behind each printed bullet', async () => {
    const { fixture, http } = await setup();
    http.expectOne('/api/v1/jobs/jp1/package').flush(pkg());
    fixture.detectChanges();

    const button = Array.from(fixture.nativeElement.querySelectorAll('button') as NodeListOf<HTMLButtonElement>).find(
      (candidate) => candidate.textContent?.includes('Show evidence'),
    );
    expect(button?.getAttribute('aria-expanded')).toBe('false');
    button?.click();
    http.expectOne('/api/v1/jobs/jp1/resumes/rv1/evidence').flush({
      resumeId: 'rv1',
      version: 1,
      origin: 'standard',
      printed: [
        {
          section: 'Experience',
          entry: 'Registered Nurse, County Clinic',
          text: 'Provided wound care on a medical unit.',
          sources: [
            {
              kind: 'job',
              sourceId: 'exp1',
              label: 'Registered Nurse at County Clinic',
              quote: 'Provided wound care on a medical unit.',
              sourceVersion: 'Job write-up version 1, saved 2026-12-14',
              status: 'confirmed',
              setting: 'professional',
              backs: [{ requirement: 'Wound care', part: 'Wound care', group: 'required', support: 'direct' }],
              reason: 'Shows Wound care.',
            },
          ],
        },
      ],
      potential: [],
      note: 'Every bullet is one of your saved lines.',
    });
    fixture.detectChanges();

    const page = text(fixture);
    expect(page).toContain('Job write-up version 1, saved 2026-12-14');
    expect(page).toContain('confirmed');
    expect(fixture.nativeElement.querySelector('#evidence-panel details summary')).not.toBeNull();
    expect(button?.getAttribute('aria-expanded')).toBe('true');
    http.verify();
  });

  it('rematches after an approved answer and opens the new version', async () => {
    const { fixture, http } = await setup();
    http
      .expectOne('/api/v1/jobs/jp1/package')
      .flush(pkg({ evidenceChanged: true, canRegenerate: true, interview: { open: 0, answered: 1, dismissed: 0, waiting: 0, approved: 1, rejected: 0 } }));
    fixture.detectChanges();

    fixture.componentInstance.rematch();
    http.expectOne((request) => request.method === 'POST' && request.url === '/api/v1/jobs/jp1/match').flush({});
    await vi.advanceTimersByTimeAsync(1500);
    http.expectOne('/api/v1/jobs/jp1/package').flush(pkg({ status: 'matching' }));
    await vi.advanceTimersByTimeAsync(1500);
    http.expectOne('/api/v1/jobs/jp1/package').flush(pkg());
    http
      .expectOne((request) => request.method === 'POST' && request.url === '/api/v1/jobs/jp1/resumes')
      .flush({ id: 'rv2' });
    http
      .expectOne((request) => request.url === '/api/v1/jobs/jp1/package' && request.params.get('resume') === 'rv2')
      .flush(
        pkg({
          selectedResumeId: 'rv2',
          versions: [
            { id: 'rv2', version: 2, origin: 'standard', createdAt: '2026-12-14T17:00:00Z', coverage: 64, sent: false },
            { id: 'rv1', version: 1, origin: 'standard', createdAt: '2026-12-14T16:00:00Z', coverage: 58, sent: true },
          ],
        }),
      );
    fixture.detectChanges();

    const page = text(fixture);
    expect(page).toContain('Version 2');
    expect(page).toContain('sent, frozen');
    expect(fixture.componentInstance.working()).toBe('');
    http.verify();
  });

  it('starts the AI run the person chose, writes drafts after the match, and prints the one they pick', async () => {
    const { fixture, http, navigate } = await setup({ mode: 'ai' });
    http.expectOne('/api/v1/jobs/jp1/package').flush(pkg({ aiAvailable: true }));
    expect(navigate).toHaveBeenCalled();
    http
      .expectOne((request) => request.method === 'POST' && request.url === '/api/v1/jobs/jp1/tailor-runs')
      .flush({ ...readyRun, status: 'analyzing', drafts: [] });
    await vi.advanceTimersByTimeAsync(0);
    http.expectOne('/api/v1/tailor-runs/run1').flush({ ...readyRun, status: 'matched', drafts: [] });
    http
      .expectOne((request) => request.method === 'POST' && request.url === '/api/v1/tailor-runs/run1/drafts')
      .flush({ ...readyRun, status: 'writing', drafts: [] });
    await vi.advanceTimersByTimeAsync(0);
    http.expectOne('/api/v1/tailor-runs/run1').flush(readyRun);
    http.expectOne((request) => request.url === '/api/v1/jobs/jp1/package').flush(pkg({ aiAvailable: true }));
    fixture.detectChanges();

    expect(text(fixture)).toContain('Draft 2');
    fixture.componentInstance.print(2);
    http
      .expectOne((request) => request.method === 'POST' && request.url === '/api/v1/tailor-runs/run1/drafts/2/resume')
      .flush({ id: 'rv2' });
    http
      .expectOne((request) => request.url === '/api/v1/jobs/jp1/package' && request.params.get('resume') === 'rv2')
      .flush(
        pkg({
          aiAvailable: true,
          selectedResumeId: 'rv2',
          aiRun: { id: 'run1', status: 'ready', error: '', drafts: 2, latestDraft: 2, printed: [2] },
          versions: [
            { id: 'rv2', version: 2, origin: 'ai', createdAt: '2026-12-14T17:00:00Z', coverage: 60, sent: false },
            { id: 'rv1', version: 1, origin: 'standard', createdAt: '2026-12-14T16:00:00Z', coverage: 58, sent: false },
          ],
        }),
      );
    fixture.detectChanges();
    expect(text(fixture)).toContain('AI-enhanced');
    expect(text(fixture)).toContain('printed');
    http.verify();
  });

  it('says the posting was not found for another account', async () => {
    const { fixture, http } = await setup();
    http.expectOne('/api/v1/jobs/jp1/package').flush('no', { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    expect(text(fixture)).toContain('This posting was not found');
    http.verify();
  });
});
