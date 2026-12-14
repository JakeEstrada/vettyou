import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Injectable, inject } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { STARTUP_RETRIES, STARTUP_RETRY_MS, STARTUP_TIMEOUT_MS, Startup, startupInterceptor } from './startup';

@Injectable({ providedIn: 'root' })
class HttpClientProbe {
  private readonly http = inject(HttpClient);

  get() {
    return this.http.get('/api/v1/health');
  }

  post() {
    return this.http.post('/api/v1/applications', {});
  }
}

describe('startupInterceptor', () => {
  it('retries a safe request that meets a waking server', async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([startupInterceptor])),
        provideHttpClientTesting(),
        { provide: STARTUP_TIMEOUT_MS, useValue: 5_000 },
        { provide: STARTUP_RETRIES, useValue: 2 },
        { provide: STARTUP_RETRY_MS, useValue: 0 },
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const startup = TestBed.inject(Startup);
    let status = '';
    TestBed.inject(HttpClientProbe).get().subscribe({
      next: () => {
        status = 'ok';
      },
    });
    http.expectOne('/api/v1/health').flush('asleep', { status: 503, statusText: 'Service Unavailable' });
    await new Promise((resolve) => setTimeout(resolve, 20));
    http.expectOne('/api/v1/health').flush({ status: 'ok' });
    expect(status).toBe('ok');
    expect(startup.failed()).toBe('');
    http.verify();
  });

  it('does not retry a saved action', () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([startupInterceptor])),
        provideHttpClientTesting(),
        { provide: STARTUP_TIMEOUT_MS, useValue: 5_000 },
        { provide: STARTUP_RETRIES, useValue: 2 },
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const startup = TestBed.inject(Startup);
    TestBed.inject(HttpClientProbe).post().subscribe({
      error: () => undefined,
    });
    http.expectOne('/api/v1/applications').flush('asleep', { status: 503, statusText: 'Service Unavailable' });
    http.expectNone('/api/v1/applications');
    expect(startup.failed()).toContain('was not saved');
    http.verify();
  });
});
