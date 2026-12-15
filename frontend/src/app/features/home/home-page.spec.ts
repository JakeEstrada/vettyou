import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Session } from '../../core/auth/session';
import { words } from '../dashboard/dashboard-fixtures';
import { HomePage } from './home-page';
import { SAMPLE_APPLICATIONS } from './sample-applications';
import { NEEDS, sampleSegs } from './sample-resume';

async function signedOut() {
  await TestBed.configureTestingModule({
    imports: [HomePage],
    providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
  }).compileComponents();

  const fixture = TestBed.createComponent(HomePage);
  const http = TestBed.inject(HttpTestingController);
  http.expectOne('/api/v1/me').flush({ message: 'Sign in required.' }, { status: 401, statusText: 'Unauthorized' });
  http.expectOne('/api/v1/profile').flush({ message: 'Sign in required.' }, { status: 401, statusText: 'Unauthorized' });
  await fixture.whenStable();
  fixture.detectChanges();
  return { fixture, http, el: fixture.nativeElement as HTMLElement };
}

/** An empty account's dashboard: applications, saved postings, then the sections that load themselves. */
async function emptyDashboard(fixture: ComponentFixture<HomePage>, http: HttpTestingController) {
  http.expectOne('/api/v1/applications').flush([]);
  http.expectOne('/api/v1/jobs').flush([]);
  await fixture.whenStable();
  fixture.detectChanges();
  http.expectOne('/api/v1/review').flush([]);
  http
    .expectOne('/api/v1/mail/connection')
    .flush({ connected: false, email: '', host: 'mail.privateemail.com', port: 993, verifiedAt: null });
  http.expectOne('/api/v1/knowledge').flush([]);
  await fixture.whenStable();
  fixture.detectChanges();
}

describe('HomePage', () => {
  it('shows a sample resume, its coverage score, and the paste step when nobody is signed in', async () => {
    const { http, el } = await signedOut();
    const text = el.textContent as string;

    expect(text).toContain('Paste the job. Keep what you can prove.');
    expect(text).toContain('or just its link');
    expect(text).toContain('never invents');
    expect(el.querySelector('[aria-label="Sample resume"]')).not.toBeNull();
    expect(text).toContain('Sample candidate');
    expect(text).not.toContain('Scored against a');
    expect(el.querySelector('.big strong')?.textContent).toBe('54');
    expect(text).toContain('4 matched count 1 each. 5 partial count half. 3 missing. 6.5 of 12 requirements is 54.');
    expect(words(el.querySelector('.groups [data-kind="miss"]'))).toContain('Experience with Jira');
    expect(words(el.querySelector('.groups [data-kind="miss"]'))).toContain('System design');
    expect(words(el.querySelector('.groups [data-kind="miss"]'))).toContain('Data structures');
    expect(text).toContain('Vettyou estimate · not an employer ATS score');
    expect(text).toContain('Just paste the text, or the link');
    expect(text).toContain('LinkedIn, Indeed, and Workday links ask you to paste the text');
    expect(text).toContain('Create an account');
    expect(text).toContain('Log in');
    expect(el.querySelector('a[href="/different"]')?.textContent).toContain('What makes Vettyou different');
    expect(el.querySelectorAll('.reqs li').length).toBe(NEEDS.length);
    http.verify();
  });

  it('keeps names, employers, schools, projects, and contact details off the public sample', async () => {
    const { http, el } = await signedOut();
    const text = el.textContent as string;

    for (const word of [
      'Jake',
      'Estrada',
      'Hadrian',
      'Opus',
      'Liminal',
      'Liminnality',
      'San Clemente',
      'Lake Forest',
      'Finantrac',
      'Lightwall',
      'Fullerton',
      'Saddleback',
      'Udemy',
      '949',
      '@',
    ]) {
      expect(text).not.toContain(word);
    }
    http.verify();
  });

  it('points every scored requirement at a highlighted resume line', async () => {
    const ids = NEEDS.map((need) => need.id);
    const shown = NEEDS.filter((need) => need.status !== 'Missing').map((need) => need.id);
    const cited = sampleSegs().flatMap((seg) => (seg.need ? [seg.need] : []));
    expect(cited.every((need) => ids.includes(need))).toBe(true);
    expect(shown.every((id) => cited.includes(id))).toBe(true);
    expect(NEEDS.filter((need) => need.status === 'Missing').every((need) => !cited.includes(need.id))).toBe(true);

    const { http, el, fixture } = await signedOut();
    const hits = Array.from(el.querySelectorAll<HTMLElement>('app-sample-sheet .hit'));
    expect(hits.length).toBe(cited.length);
    expect(hits.some((hit) => hit.classList.contains('ok'))).toBe(true);
    expect(hits.some((hit) => hit.classList.contains('part'))).toBe(true);

    const github = hits.find((hit) => hit.textContent === 'GitHub')!;
    github.click();
    fixture.detectChanges();
    expect(el.querySelector('.legend')?.textContent).toContain('A visible body of work');
    expect(github.getAttribute('aria-pressed')).toBe('true');
    expect(el.querySelector('.reqs li.on')?.textContent).toContain('A visible body of work');

    const ai = hits.find((hit) => hit.textContent === 'AI-native')!;
    ai.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }));
    fixture.detectChanges();
    expect(el.querySelector('.legend')?.textContent).toContain('Partial');
    expect(el.querySelector('.legend')?.textContent).toContain('No measured speed-up from AI');
    http.verify();
  });

  it('shows a sample job card, a sample dashboard, and the job coach', async () => {
    const { http, el, fixture } = await signedOut();

    const card = el.querySelector('.track app-job-card') as HTMLElement;
    expect(words(card.querySelector('h3'))).toBe('Forward Deployed Engineer');
    expect(words(card.querySelector('.pill'))).toBe('Received');
    expect(words(card.querySelector('.score'))).toBe(
      'Vettyou estimate 54 /100 When sent · resume version 1 Shown 4 Partial 5 Needs you 1 Missing 3 Not an employer ATS score',
    );
    expect(Array.from(card.querySelectorAll('.steps li')).map(words)).toEqual([
      'Saved Dec 3, 2026',
      'Sent Dec 5, 2026',
      'Received Dec 5, 2026',
      'Reply Waiting on a reply',
    ]);
    expect(words(card)).toContain('Email from Talent team · Dec 5, 2026');
    expect(words(card.querySelector('.facts'))).toContain('Posting Pasted text');
    expect(card.querySelector('a')).toBeNull();

    const tabs = Array.from(card.querySelectorAll<HTMLButtonElement>('[role="tab"]'));
    expect(tabs.map(words)).toEqual(['Overview', 'ATS breakdown', 'Tailored resume', 'Job posting', 'Email 1', 'Notes']);
    const seen: Record<string, string> = {};
    for (const tab of tabs) {
      tab.click();
      fixture.detectChanges();
      seen[words(tab)] = words(card.querySelector('[role="tabpanel"]'));
      expect(tab.getAttribute('aria-selected')).toBe('true');
    }
    expect(seen['ATS breakdown']).toContain('4 matched count 1 each. 5 partial count half. 3 missing. 6.5 of 12 requirements is 54.');
    expect(seen['ATS breakdown']).toContain('Experience with Jira');
    expect(seen['ATS breakdown']).toContain('Data structures');
    expect(seen['ATS breakdown']).toContain('Eligible to access export-controlled information');
    expect(seen['ATS breakdown']).toContain('Readability checks 8 of 8 passed');
    expect(seen['Tailored resume']).toContain('This is the version you sent.');
    expect(seen['Tailored resume']).toContain('Version 1 54/100 Dec 4, 2026 Sent');
    expect(seen['Job posting']).toContain('What we look for');
    expect(seen['Email 1']).toContain('Application received Talent team Dec 5, 2026 We received your application');
    expect(seen['Notes']).toContain('Ask how many days a week are on site');
    expect(card.querySelector('textarea')).toBeNull();
    expect(card.textContent).not.toContain('@');

    tabs[5].dispatchEvent(new KeyboardEvent('keydown', { key: 'Home' }));
    fixture.detectChanges();
    expect(tabs[0].getAttribute('aria-selected')).toBe('true');
    expect(tabs[0].tabIndex).toBe(0);
    expect(tabs[5].tabIndex).toBe(-1);
    tabs[0].dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowLeft' }));
    fixture.detectChanges();
    expect(tabs[5].getAttribute('aria-selected')).toBe('true');
    expect(document.activeElement).toBe(tabs[5]);
    tabs[2].click();
    fixture.detectChanges();
    expect(card.querySelectorAll('[role="tabpanel"] app-sample-sheet').length).toBe(1);

    const board = el.querySelector('.seen app-dashboard-preview')!;
    expect(board.textContent).toContain('Sample data');
    expect(Array.from(board.querySelectorAll('.tiles li')).map(words)).toEqual([
      'Applications sent 22 Oct 7 – Dec 11, 2026',
      'Heard back 14 of 22 sent · 8 still waiting',
      'Moving forward 6 1 offer · 2 interviews',
      'Median Vettyou estimate 72.5 of the resumes you sent',
    ]);
    expect(board.querySelectorAll('app-sent-chart tbody tr').length).toBe(10);
    expect(board.querySelectorAll('app-estimate-chart circle').length).toBe(SAMPLE_APPLICATIONS.length);
    expect(Array.from(board.querySelectorAll('.rail span')).map(words)).toEqual([
      'Vettyou',
      'Home',
      'Resume',
      'ATS global',
      'Meet Limmy',
    ]);
    const columns = Array.from(board.querySelectorAll('.board .column'));
    expect(columns.map((column) => words(column.querySelector('h3')))).toEqual([
      'Applications 8',
      'Moving forward 6',
      'Rejections 8',
    ]);
    expect(columns.every((column) => column.querySelectorAll('.ticket').length === 3)).toBe(true);
    expect(words(columns[2].querySelector('.ticket'))).toBe('Platform Engineer Cloud infrastructure company Dec 1, 2026 80/100');
    expect(words(columns[1])).not.toContain('Platform Engineer');
    expect(columns.map((column) => words(column.querySelector('.more')))).toEqual([
      'and 5 more',
      'and 3 more',
      'and 5 more',
    ]);
    expect(board.querySelector('button, a')).toBeNull();
    expect(words(board.querySelector('.note'))).toContain(
      'Among 22 applications sent Oct 7 – Dec 11, 2026, 14 heard back: 6 moving forward and 8 rejected.',
    );
    expect(board.textContent).toContain('not your odds of hearing back');

    const coach = el.querySelector('.coach')!.textContent as string;
    expect(coach).toContain('Meet Limmy, your interdimensional job coach');
    expect(coach).toContain('nothing made up');
    expect(coach).toContain('Coming next');
    expect(coach).toContain('plain English');
    expect(coach).not.toContain('corner');
    const art = Array.from(el.querySelectorAll('.coach .art img')).map((img) => img.getAttribute('src'));
    expect(art).toEqual(['mascot/body.webp', 'mascot/side-wave.webp', 'mascot/head.webp', 'mascot/arm-wave.webp']);
    http.verify();
  });

  it('opens on the dashboard when signed in, with email and the record on the same page', async () => {
    await TestBed.configureTestingModule({
      imports: [HomePage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(HomePage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/me').flush({ id: '11111111-1111-1111-1111-111111111111', email: 'sample.user@example.com' });
    http.expectOne('/api/v1/profile').flush({
      displayName: 'Sample User',
      email: '',
      phone: '',
      location: '',
      website: '',
      linkedin: '',
    });
    await fixture.whenStable();
    fixture.detectChanges();
    await emptyDashboard(fixture, http);

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('h1')?.textContent).toBe('Dashboard');
    expect(el.textContent).toContain('No sent applications yet.');
    expect(Array.from(el.querySelectorAll('h2')).map((heading) => heading.textContent?.trim())).toEqual([
      'Applications',
      'Email',
      'Your record',
    ]);
    expect(el.querySelector('app-dashboard-preview')).toBeNull();
    expect(el.textContent).not.toContain('ATS score:');
    http.verify();
  });

  it('switches to the public home page when you sign out', async () => {
    await TestBed.configureTestingModule({
      imports: [HomePage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(HomePage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/me').flush({ id: '11111111-1111-1111-1111-111111111111', email: 'sample.user@example.com' });
    http.expectOne('/api/v1/profile').flush({
      displayName: 'Sample User',
      email: '',
      phone: '',
      location: '',
      website: '',
      linkedin: '',
    });
    await fixture.whenStable();
    fixture.detectChanges();
    await emptyDashboard(fixture, http);
    expect((fixture.nativeElement as HTMLElement).querySelector('h1')?.textContent).toBe('Dashboard');

    TestBed.inject(Session).signOut().subscribe();
    http.expectOne('/api/v1/auth/logout').flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent as string;
    expect(text).toContain('Paste the job. Keep what you can prove.');
    expect(text).not.toContain('Every application you sent');
    http.verify();
  });
});
