import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { CapacityPage } from './capacity-page';

describe('CapacityPage', () => {
  it('shows queue depth and hides another account’s job text', async () => {
    await TestBed.configureTestingModule({
      imports: [CapacityPage],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    const fixture = TestBed.createComponent(CapacityPage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/ops').flush({
      queue: {
        queued: 4,
        running: 1,
        dead: 0,
        oldestQueuedSeconds: 12,
        doneLastHour: 3,
        p50Ms: 40,
        p95Ms: 90,
      },
      kinds: [{ kind: 'job-read', queued: 4, running: 1 }],
      processes: [
        {
          role: 'all',
          heapUsedMb: 180,
          heapMaxMb: 384,
          rssMb: 320,
          cpuLoad: 0.2,
          poolActive: 1,
          poolIdle: 1,
          poolWaiting: 0,
          poolMax: 5,
          inFlight: 1,
        },
      ],
      provider: { name: 'openai', inUse: 1, maxInFlight: 1 },
      guidelines: [
        {
          id: 'memory',
          status: 'within',
          reading: 'Highest resident set is 320 MB.',
          guideline: 'A $7 Render instance has 512 MB.',
        },
      ],
    });
    http.expectOne('/api/v1/ops/ai').flush({
      priceVersion: 'openai-standard-2026-12-14',
      note: 'They are not an invoice. No prompt or answer text is stored.',
      calls: 2,
      failed: 0,
      promptTokens: 1000,
      completionTokens: 100,
      estimatedCostMicros: 250,
      retries: 0,
      validationFailures: 0,
      steps: [
        {
          promptVersion: 'job_posting',
          calls: 2,
          failed: 0,
          promptTokens: 1000,
          completionTokens: 100,
        },
      ],
      recent: [
        {
          id: 'run-1',
          provider: 'openai',
          model: 'gpt-5-mini',
          promptVersion: 'job_posting',
          kind: 'chat',
          status: 'ok',
          promptTokens: 1000,
          completionTokens: 100,
          estimatedCostMicros: 250,
          durationMs: 40,
          retries: 0,
          validationFailures: 0,
          errorCode: '',
          createdAt: '2026-12-14T16:00:00Z',
        },
      ],
      generations: [
        {
          postingId: 'posting-1',
          tailorRuns: 1,
          calls: 2,
          failed: 0,
          promptTokens: 1000,
          completionTokens: 100,
          estimatedCostMicros: 250,
          embeddingCostMicros: 10,
          retryCostMicros: null,
          retries: 0,
          validationFailures: 1,
          modelMs: 1500,
          spanMs: 4200,
          firstAt: '2026-12-14T15:59:56Z',
          lastAt: '2026-12-14T16:00:00Z',
          stages: [
            {
              stage: 'posting_read',
              calls: 1,
              promptTokens: 900,
              completionTokens: 100,
              estimatedCostMicros: 240,
              modelMs: 1400,
              validationFailures: 1,
            },
          ],
        },
      ],
    });
    await fixture.whenStable();
    fixture.detectChanges();
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Cost by generation');
    expect(text).toContain('posting_read');
    expect(text).toContain('4.2 s total');
    expect(text).toContain('Queued');
    expect(text).toContain('4');
    expect(text).toContain('512 MB');
    expect(text).toContain('job-read');
    expect(text).not.toContain('clinic-note');
    expect(text).toContain('not an invoice');
    expect(text).toContain('gpt-5-mini');
    expect(text).toContain('Calls by step');
    http.verify();
  });

  it('tells an account without access that the view is closed', async () => {
    await TestBed.configureTestingModule({
      imports: [CapacityPage],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    const fixture = TestBed.createComponent(CapacityPage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/ops').flush('no', { status: 404, statusText: 'Not Found' });
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('does not have the capacity view');
    http.verify();
  });
});
