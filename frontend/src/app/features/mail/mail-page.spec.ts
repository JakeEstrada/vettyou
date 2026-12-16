import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { MailPage } from './mail-page';

describe('MailPage', () => {
  it('lets Limmy explain why to connect, without the long copy', async () => {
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
    expect(text).toContain('Connect the mailbox you apply from');
    expect(text).toContain('job-search address');
    expect(text).not.toContain('Vettyou reads applications and employer replies over IMAP');
    expect(text).not.toContain('Namecheap Private Email');
    expect(fixture.nativeElement.querySelector('app-limmy-figure')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('app-mailbox-connect')).not.toBeNull();
    http.verify();
  });
});
