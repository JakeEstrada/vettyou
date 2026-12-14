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
    await fixture.whenStable();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Queued');
    expect(text).toContain('4');
    expect(text).toContain('512 MB');
    expect(text).toContain('job-read');
    expect(text).not.toContain('clinic-note');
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
