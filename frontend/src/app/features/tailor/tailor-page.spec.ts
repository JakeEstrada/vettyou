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

  it('shows each requirement beside the saved line before a draft exists', async () => {
    const { fixture, http } = await setup();
    fixture.detectChanges();
    (fixture.nativeElement as HTMLElement).querySelector('button')?.dispatchEvent(new Event('click'));
    http.expectOne('/api/v1/jobs/jp1/tailor-runs').flush({ ...matched, status: 'analyzing', matches: [] });
    vi.advanceTimersByTime(0);
    http.expectOne('/api/v1/tailor-runs/run1').flush(matched);
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Build semantic search for the catalog');
    expect(text).toContain('Nearest by embedding');
    expect(text).toContain('Built a semantic search feature for the product catalog.');
    expect(text).toContain('Elasticsearch experience');
    expect(text).toContain('Write the draft');
    expect(text).not.toContain('Version 1');
    http.verify();
  });

  it('shows record coverage beside draft coverage and keeps the review', async () => {
    const { fixture, http } = await setup();
    fixture.detectChanges();
    (fixture.nativeElement as HTMLElement).querySelector('button')?.dispatchEvent(new Event('click'));
    http.expectOne('/api/v1/jobs/jp1/tailor-runs').flush({ ...matched, status: 'writing', matches: [] });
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
    expect(text).toContain('Vettyou estimates, not an employer ATS score');
    expect(text).not.toContain('ATS score:');
    expect(text).toContain('omitted');
    expect(text).toContain('Add the design-doc line.');
    expect(text).toContain('1 / 1');
    expect(text).toContain('0 / 1');
    http.verify();
  });
});
