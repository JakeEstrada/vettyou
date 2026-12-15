import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { MIXED } from './dashboard-fixtures';
import { DashboardPage } from './dashboard-page';

async function load(respond: (http: HttpTestingController) => void) {
  await TestBed.configureTestingModule({
    imports: [DashboardPage],
    providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
  }).compileComponents();
  const fixture = TestBed.createComponent(DashboardPage);
  const http = TestBed.inject(HttpTestingController);
  respond(http);
  await fixture.whenStable();
  fixture.detectChanges();
  return { http, el: fixture.nativeElement as HTMLElement };
}

describe('DashboardPage', () => {
  it("charts the signed-in account's own applications", async () => {
    const { http, el } = await load((mock) => mock.expectOne('/api/v1/applications').flush(MIXED));
    expect(el.querySelector('h1')?.textContent).toBe('Dashboard');
    expect(el.querySelector('.tiles li strong')?.textContent).toBe('4');
    expect(el.textContent).toContain('Charge Nurse');
    expect(el.textContent).toContain('Pipe Welder');
    expect(el.querySelector('a[href="/scores"]')?.textContent).toBe('ATS global');
    expect(el.querySelector('a[href="/applications?card=n1"]')?.textContent).toBe('Charge Nurse');
    expect(el.querySelector('a[href="/applications?card=w1"]')?.textContent).toBe('Pipe Welder');
    http.verify();
  });

  it('asks a signed-out visitor to log in', async () => {
    const { http, el } = await load((mock) =>
      mock.expectOne('/api/v1/applications').flush({ message: 'Sign in required.' }, { status: 401, statusText: 'Unauthorized' }),
    );
    expect(el.textContent).toContain('to see your dashboard.');
    expect(el.querySelector('app-application-dashboard')).toBeNull();
    http.verify();
  });

  it('shows a load failure as an alert', async () => {
    const { http, el } = await load((mock) =>
      mock.expectOne('/api/v1/applications').flush({ message: 'Try again.' }, { status: 500, statusText: 'Server Error' }),
    );
    expect(el.querySelector('[role="alert"]')).not.toBeNull();
    http.verify();
  });
});
