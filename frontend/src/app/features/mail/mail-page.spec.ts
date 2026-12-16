import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { MailPage } from './mail-page';

describe('MailPage', () => {
  it('recommends a job-search mailbox and shows the connect form', async () => {
    await TestBed.configureTestingModule({
      imports: [MailPage],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    const fixture = TestBed.createComponent(MailPage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/mail/connection').flush({
      connected: false,
      email: '',
      host: 'mail.privateemail.com',
      port: 993,
      verifiedAt: null,
    });
    fixture.detectChanges();
    const text = fixture.nativeElement.textContent as string;
    expect(fixture.nativeElement.querySelector('h1')?.textContent).toBe('Connect email');
    expect(text).toContain('only for job searches');
    expect(text).toContain('dedicated to job searches');
    expect(fixture.nativeElement.querySelector('app-mailbox-connect')).not.toBeNull();
    http.verify();
  });
});
