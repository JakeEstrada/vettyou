import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { MIXED, words } from './dashboard-fixtures';
import { DashboardPage } from './dashboard-page';

const SIGNED_OUT = { message: 'Sign in required.' };

async function signedIn(items = MIXED) {
  await TestBed.configureTestingModule({
    imports: [DashboardPage],
    providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
  }).compileComponents();
  const fixture = TestBed.createComponent(DashboardPage);
  const http = TestBed.inject(HttpTestingController);
  http.expectOne('/api/v1/applications').flush(items);
  http.expectOne('/api/v1/jobs').flush([]);
  await fixture.whenStable();
  fixture.detectChanges();
  return { fixture, http, el: fixture.nativeElement as HTMLElement };
}

describe('DashboardPage', () => {
  it('holds the charts and the board on one page like the landing sample', async () => {
    const { http, el } = await signedIn();
    expect(el.querySelector('h1')?.textContent).toBe('Dashboard');
    expect(el.querySelector('.intro')).toBeNull();
    expect(el.querySelector('.tiles li strong')?.textContent).toBe('4');
    expect(words(el.querySelector('.board [data-column="forward"]'))).toContain('Charge Nurse');
    expect(el.querySelector('a[href="/learning"]')?.textContent).toBe('Skills to learn');

    const headings = Array.from(el.querySelectorAll('h2')).map((heading) => heading.textContent?.trim());
    expect(headings).toEqual(['Applications']);
    expect(el.querySelector('app-evidence-record')).toBeNull();
    expect(el.querySelector('app-mailbox-connect')).toBeNull();
    const rejected = el.querySelector('.board [data-column="rejected"]');
    expect(words(rejected)).toContain('Pipe Welder');
    expect(el.textContent).not.toContain('Waiting on you');
    http.verify();
  });

  it('keeps the empty layout when nothing has been sent', async () => {
    const { http, el } = await signedIn([]);
    expect(el.querySelector('.tiles li strong')?.textContent).toBe('0');
    expect(el.querySelector('app-sent-chart')).not.toBeNull();
    expect(words(el.querySelector('.board [data-column="sent"]'))).toContain('Applications');
    expect(words(el.querySelector('.board [data-column="forward"]'))).toContain('Moving forward');
    expect(words(el.querySelector('.board [data-column="rejected"]'))).toContain('Rejections');
    expect(el.querySelectorAll('.board .empty').length).toBe(3);
    http.verify();
  });

  it('does not ask the person to approve every stored line', async () => {
    const { http, el } = await signedIn();
    expect(el.querySelector('app-review-queue')).toBeNull();
    expect(el.textContent).not.toContain('Waiting on you');
    expect(el.textContent).not.toContain('until you approve it');
    http.verify();
  });

  it('asks a signed-out visitor to log in', async () => {
    await TestBed.configureTestingModule({
      imports: [DashboardPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    const fixture = TestBed.createComponent(DashboardPage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/applications').flush(SIGNED_OUT, { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('to see your dashboard.');
    expect(el.querySelector('app-application-dashboard')).toBeNull();
    expect(el.querySelector('app-mailbox-connect')).toBeNull();
    http.verify();
  });

  it('shows a load failure as an alert', async () => {
    await TestBed.configureTestingModule({
      imports: [DashboardPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    const fixture = TestBed.createComponent(DashboardPage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/applications').flush({ message: 'Try again.' }, { status: 500, statusText: 'Server Error' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('[role="alert"]')).not.toBeNull();
    http.verify();
  });
});
