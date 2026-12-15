import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';

import { Session } from '../../core/auth/session';
import { LoginPage } from './login-page';

const ACCOUNT = { id: '11111111-1111-1111-1111-111111111111', email: 'sample.welder@example.com' };

async function logIn() {
  await TestBed.configureTestingModule({
    imports: [LoginPage],
    providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
  }).compileComponents();

  const router = TestBed.inject(Router);
  vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
  const fixture = TestBed.createComponent(LoginPage);
  const http = TestBed.inject(HttpTestingController);
  http.expectOne('/api/v1/me').flush(null, { status: 401, statusText: 'Unauthorized' });

  fixture.componentInstance.form.setValue({ email: ACCOUNT.email, password: 'password1' });
  fixture.componentInstance.submit();
  http.expectOne('/api/v1/auth/login').flush(ACCOUNT);
  expect(TestBed.inject(Session).account()).toEqual(ACCOUNT);
  http.expectOne('/api/v1/me').flush(ACCOUNT);
  return { http, router, fixture };
}

function drainProviders(http: HttpTestingController): void {
  for (const request of http.match('/api/v1/auth/providers')) {
    request.flush({ providers: [] });
  }
}

function flushRecord(http: HttpTestingController, record: { jobs?: unknown[]; applications?: unknown[] }): void {
  http.expectOne('/api/v1/experiences').flush(record.jobs ?? []);
  http.expectOne('/api/v1/projects').flush([]);
  http.expectOne('/api/v1/educations').flush([]);
  http.expectOne('/api/v1/applications').flush(record.applications ?? []);
}

describe('LoginPage', () => {
  it('opens the dashboard for an account that already has a record', async () => {
    const { http, router, fixture } = await logIn();
    flushRecord(http, {
      jobs: [{ id: 'j1', employer: 'Gulf Fabrication', title: 'Pipe Welder', startDate: null, endDate: null, current: true }],
    });
    await fixture.whenStable();

    expect(router.navigateByUrl).toHaveBeenCalledWith('/');
    drainProviders(http);
    http.verify();
  });

  it('sends a new account to the resume upload', async () => {
    const { http, router, fixture } = await logIn();
    flushRecord(http, {});
    await fixture.whenStable();

    expect(router.navigateByUrl).toHaveBeenCalledWith('/resume');
    drainProviders(http);
    http.verify();
  });

  it('still opens the dashboard when the record check fails', async () => {
    const { http, router, fixture } = await logIn();
    http.expectOne('/api/v1/experiences').flush(null, { status: 500, statusText: 'Server Error' });
    http.match('/api/v1/projects');
    http.match('/api/v1/educations');
    http.match('/api/v1/applications');
    await fixture.whenStable();

    expect(router.navigateByUrl).toHaveBeenCalledWith('/');
    drainProviders(http);
    http.verify();
  });
});
