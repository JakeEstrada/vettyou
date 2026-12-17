import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';

import { TailorRun } from '../../core/api/tailor-api';
import { TailorPage } from './tailor-page';

const matched: TailorRun = {
  id: 'run1',
  postingId: 'jp1',
  status: 'matched',
  error: '',
  matches: [
    {
      id: 'R1',
      group: 'required',
      text: 'Build semantic search for the catalog',
      quote: 'Build semantic search for the catalog',
      support: 'supported',
      explanation: 'The catalog search line is the same work.',
      evidence: [{ sourceId: 'E1', text: 'Built a semantic search feature for the product catalog.' }],
      nearest: [{ sourceId: 'E1', text: 'Built a semantic search feature for the product catalog.' }],
    },
    {
      id: 'R2',
      group: 'required',
      text: 'Elasticsearch experience',
      quote: 'Elasticsearch experience',
      support: 'missing',
      explanation: 'No line names Elasticsearch.',
      evidence: [],
      nearest: [],
    },
  ],
  records: {
    required: { supported: 1, partial: 0, missing: 1, earned: 1, possible: 2 },
    preferred: { supported: 0, partial: 0, missing: 0, earned: null, possible: null },
  },
  drafts: [],
  createdAt: '2026-12-01T00:00:00Z',
  updatedAt: '2026-12-01T00:00:00Z',
};

describe('TailorPage', () => {
  afterEach(() => vi.useRealTimers());

  async function setup() {
    vi.useFakeTimers();
    await TestBed.configureTestingModule({
      imports: [TailorPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: 'jp1' }) } } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(TailorPage);
    return { fixture, http: TestBed.inject(HttpTestingController) };
  }

  it('shows the Vettyou estimate from the match before a draft exists', async () => {
    const { fixture, http } = await setup();
    fixture.detectChanges();
    http.expectOne('/api/v1/jobs/jp1/tailor-runs/latest').flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();
    (fixture.nativeElement as HTMLElement).querySelector('button')?.dispatchEvent(new Event('click'));
    http.expectOne('/api/v1/jobs/jp1/tailor-runs').flush({ ...matched, status: 'analyzing', matches: [], records: null });
    vi.advanceTimersByTime(0);
    http.expectOne('/api/v1/tailor-runs/run1').flush(matched);
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Vettyou estimate');
    expect(text).toContain('50');
    expect(text).toContain('/ 100');
    expect(text).toContain('Build semantic search for the catalog');
    expect(text).toContain('Nearest by embedding');
    expect(text).toContain('Built a semantic search feature for the product catalog.');
    expect(text).toContain('Elasticsearch experience');
    expect(text).toContain('Write tailored draft');
    expect(text).not.toContain('Version 1');
    expect(text).not.toContain('ATS score:');
    http.verify();
  });

  it('can stop a stuck write and keep the match', async () => {
    const { fixture, http } = await setup();
    fixture.detectChanges();
    http.expectOne('/api/v1/jobs/jp1/tailor-runs/latest').flush({ ...matched, status: 'writing' });
    vi.advanceTimersByTime(0);
    http.expectOne('/api/v1/tailor-runs/run1').flush({ ...matched, status: 'writing' });
    fixture.detectChanges();

    const stop = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')].find((button) =>
      button.textContent?.includes('Stop'),
    );
    expect(stop).toBeTruthy();
    stop?.dispatchEvent(new Event('click'));
    http.expectOne('/api/v1/tailor-runs/run1/cancel').flush(matched);
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Write tailored draft');
    expect(text).toContain('Vettyou estimate');
    http.verify();
  });

  it('shows record coverage beside draft coverage and keeps the review', async () => {
    const { fixture, http } = await setup();
    fixture.detectChanges();
    http.expectOne('/api/v1/jobs/jp1/tailor-runs/latest').flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();
    (fixture.nativeElement as HTMLElement).querySelector('button')?.dispatchEvent(new Event('click'));
    http.expectOne('/api/v1/jobs/jp1/tailor-runs').flush({ ...matched, status: 'writing', matches: [], records: null });
    vi.advanceTimersByTime(0);
    http.expectOne('/api/v1/tailor-runs/run1').flush({
      ...matched,
      status: 'ready',
      drafts: [
        {
          version: 1,
          origin: 'writer',
          bullets: [
            {
              id: 'B1',
              employer: 'Northwind',
              title: 'Search Engineer',
              dates: '2020-01 to present',
              text: 'Built a semantic search feature for the product catalog.',
              sourceIds: ['E1'],
            },
          ],
          findings: [
            {
              id: 'F1',
              kind: 'omitted',
              bulletId: '',
              requirementId: 'R4',
              sourceIds: ['E2'],
              correction: 'Add the design-doc line.',
            },
          ],
          records: {
            required: { supported: 1, partial: 0, missing: 2, earned: 1, possible: 3 },
            preferred: { supported: 1, partial: 0, missing: 0, earned: 1, possible: 1 },
          },
          draft: {
            required: { supported: 1, partial: 0, missing: 2, earned: 1, possible: 3 },
            preferred: { supported: 0, partial: 0, missing: 1, earned: 0, possible: 1 },
          },
          createdAt: '2026-12-01T00:00:00Z',
        },
      ],
    });
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('In your records');
    expect(text).toContain('In this draft');
    expect(text).toContain('not an employer ATS score');
    expect(text).not.toContain('ATS score:');
    expect(text).toContain('omitted');
    expect(text).toContain('Add the design-doc line.');
    expect(text).toContain('1 / 1');
    expect(text).toContain('0 / 1');
    http.verify();
  });
});
