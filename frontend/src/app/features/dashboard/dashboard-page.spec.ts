import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { MailMessage } from '../../core/api/mail-api';
import { ReviewItem } from '../../core/api/review-api';
import { MIXED, application, words } from './dashboard-fixtures';
import { DashboardPage } from './dashboard-page';

const SIGNED_OUT = { message: 'Sign in required.' };

const NOT_CONNECTED = { connected: false, email: '', host: 'mail.privateemail.com', port: 993, verifiedAt: null };

const CONNECTED = {
  connected: true,
  email: 'sample.nurse@example.com',
  host: 'mail.privateemail.com',
  port: 993,
  verifiedAt: '2026-11-08T00:00:00Z',
};

const NURSE_CLAIM: ReviewItem = {
  source: 'knowledge',
  id: 'k1',
  label: 'Charge Nurse',
  text: 'Led the night shift for a 30-bed medical unit.',
  detail: 'accomplishment',
};

const WELDER_REPLY: MailMessage = {
  id: 'm1',
  sentAt: '2026-11-06T16:00:00Z',
  fromName: 'Fabrication contractor',
  fromAddress: 'jobs@fabrication.example',
  subject: 'Your application',
  snippet: 'We moved forward with other candidates.',
  quote: '',
  folder: 'INBOX',
  section: 'rejections',
  category: 'rejected',
  reviewState: 'pending',
  proposedApplicationId: 'w1',
  proposedTitle: 'Pipe Welder',
  proposedCompany: 'Fabrication contractor',
};

interface Sections {
  review?: ReviewItem[];
  mail?: typeof CONNECTED | typeof NOT_CONNECTED;
  messages?: MailMessage[];
}

async function signedIn(items = MIXED, sections: Sections = {}) {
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
  http.expectOne('/api/v1/review').flush(sections.review ?? []);
  const mail = sections.mail ?? NOT_CONNECTED;
  http.expectOne('/api/v1/mail/connection').flush(mail);
  if (mail.connected) {
    http.expectOne('/api/v1/mail/messages').flush(sections.messages ?? []);
  }
  http.expectOne('/api/v1/knowledge').flush([]);
  await fixture.whenStable();
  fixture.detectChanges();
  return { fixture, http, el: fixture.nativeElement as HTMLElement };
}

describe('DashboardPage', () => {
  it('holds the charts, the board, email, and the record on one page', async () => {
    const { http, el } = await signedIn();
    expect(el.querySelector('h1')?.textContent).toBe('Dashboard');
    expect(el.querySelector('.tiles li strong')?.textContent).toBe('4');
    expect(words(el.querySelector('.board [data-column="forward"]'))).toContain('Charge Nurse');
    expect(el.querySelector('a[href="/learning"]')?.textContent).toBe('Skills to learn');

    const headings = Array.from(el.querySelectorAll('h2')).map((heading) => heading.textContent?.trim());
    expect(headings).toEqual(['Applications', 'Email', 'Your record']);
    const rejected = el.querySelector('.board [data-column="rejected"]');
    expect(words(rejected)).toContain('Pipe Welder');
    expect(el.querySelector('#email')?.textContent).toContain('Connect email');
    expect(el.textContent).not.toContain('Waiting on you');
    http.verify();
  });

  it('puts lines waiting for approval first and keeps the record in step when one is approved', async () => {
    const { fixture, http, el } = await signedIn(MIXED, { review: [NURSE_CLAIM] });
    const queue = el.querySelector('app-review-queue');
    expect(el.querySelector('.parts')?.firstElementChild).toBe(queue);
    expect(words(queue)).toContain('Waiting on you 1');
    expect(queue?.textContent).toContain('Led the night shift for a 30-bed medical unit.');

    Array.from(queue!.querySelectorAll('button'))
      .find((button) => button.textContent?.trim() === 'Approve')!
      .click();
    http.expectOne('/api/v1/knowledge/k1/decision').flush({ id: 'k1', status: 'approved' });
    http.expectOne('/api/v1/knowledge').flush([]);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(el.textContent).not.toContain('Waiting on you');
    http.verify();
  });

  it('reads the applications again after an email is confirmed, so the board and charts follow it', async () => {
    const welder = application('w1', 'Pipe Welder', 'Fabrication contractor', 'applied', 61, '2026-11-05T16:00:00Z');
    const { fixture, http, el } = await signedIn([welder], { mail: CONNECTED, messages: [WELDER_REPLY] });
    expect(words(el.querySelector('.board [data-column="sent"]'))).toContain('Pipe Welder');

    const inbox = el.querySelector('#email')!;
    (inbox.querySelector('button.row') as HTMLButtonElement).click();
    fixture.detectChanges();
    Array.from(inbox.querySelectorAll('button'))
      .find((button) => button.textContent?.includes('Save to Pipe Welder'))!
      .click();
    http.expectOne('/api/v1/mail/messages/m1/accept').flush({});
    http.expectOne('/api/v1/applications').flush([{ ...welder, status: 'rejected' }]);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(words(el.querySelector('.board [data-column="rejected"]'))).toContain('Pipe Welder');
    expect(words(el.querySelector('.board [data-column="sent"]'))).not.toContain('Pipe Welder');
    expect(words(el.querySelector('.note'))).toContain('1 heard back: 0 moving forward and 1 rejected.');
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
