import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';

import { ContinuePage } from './continue-page';

const ACCOUNT = { id: '11111111-1111-1111-1111-111111111111', email: 'sample.welder@example.com' };

async function arrive() {
  await TestBed.configureTestingModule({
    imports: [ContinuePage],
    providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
  }).compileComponents();

  const router = TestBed.inject(Router);
  vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
  const fixture = TestBed.createComponent(ContinuePage);
  const http = TestBed.inject(HttpTestingController);
  return { http, router, fixture };
}

function flushMe(http: HttpTestingController, body: object | null, status = 200): void {
  for (const request of http.match('/api/v1/me')) {
    if (status === 200) {
      request.flush(body);
    } else {
      request.flush(null, { status, statusText: 'Unauthorized' });
    }
  }
}

describe('ContinuePage', () => {
  it('sends a new provider account to the resume upload', async () => {
    const { http, router, fixture } = await arrive();
    flushMe(http, ACCOUNT);
    http.expectOne('/api/v1/experiences').flush([]);
    http.expectOne('/api/v1/projects').flush([]);
    http.expectOne('/api/v1/educations').flush([]);
    http.expectOne('/api/v1/applications').flush([]);
    await fixture.whenStable();

    expect(router.navigateByUrl).toHaveBeenCalledWith('/resume');
    http.verify();
  });

  it('opens the dashboard when the account already has a record', async () => {
    const { http, router, fixture } = await arrive();
    flushMe(http, ACCOUNT);
    http.expectOne('/api/v1/experiences').flush([{ id: 'j1' }]);
    http.expectOne('/api/v1/projects').flush([]);
    http.expectOne('/api/v1/educations').flush([]);
    http.expectOne('/api/v1/applications').flush([]);
    await fixture.whenStable();

    expect(router.navigateByUrl).toHaveBeenCalledWith('/');
    http.verify();
  });

  it('returns to log in when the provider session is missing', async () => {
    const { http, router, fixture } = await arrive();
    flushMe(http, null, 401);
    await fixture.whenStable();

    expect(router.navigateByUrl).toHaveBeenCalledWith('/login?error=failed');
    http.verify();
  });
});
