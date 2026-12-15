import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { socialErrorMessage } from './social-error';
import { SocialSignIn } from './social-sign-in';

describe('social sign-in', () => {
  it('explains a provider error without repeating the query text', () => {
    expect(socialErrorMessage('email')).toContain('verified email');
    expect(socialErrorMessage('denied')).toContain('cancelled');
    expect(socialErrorMessage('unavailable')).toContain('not set up');
    expect(socialErrorMessage('failed')).toContain('did not finish');
    expect(socialErrorMessage('<script>')).toBe('');
    expect(socialErrorMessage(null)).toBe('');
  });

  it('offers only the configured providers', async () => {
    await TestBed.configureTestingModule({
      imports: [SocialSignIn],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    const fixture = TestBed.createComponent(SocialSignIn);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/auth/providers').flush({ providers: ['google', 'nope', 'github', 'linkedin'] });
    fixture.detectChanges();

    const links = [...fixture.nativeElement.querySelectorAll('a')].map((link: HTMLAnchorElement) => ({
      text: link.textContent,
      href: link.getAttribute('href'),
    }));
    expect(links).toEqual([
      { text: 'Continue with Google', href: '/api/v1/auth/social/google' },
      { text: 'Continue with GitHub', href: '/api/v1/auth/social/github' },
      { text: 'Continue with LinkedIn', href: '/api/v1/auth/social/linkedin' },
    ]);
    expect(fixture.nativeElement.textContent).not.toContain('nope');
    http.verify();
  });

  it('still offers all three when none are configured yet', async () => {
    await TestBed.configureTestingModule({
      imports: [SocialSignIn],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    const fixture = TestBed.createComponent(SocialSignIn);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/auth/providers').flush({ providers: [] });
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelectorAll('a')).toHaveLength(3);
    http.verify();
  });
});
