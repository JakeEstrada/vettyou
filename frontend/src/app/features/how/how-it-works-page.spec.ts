import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Account } from '../../core/auth/auth-api';
import { Session } from '../../core/auth/session';
import { HowItWorksPage } from './how-it-works-page';

function render(account: Account | null) {
  TestBed.configureTestingModule({
    imports: [HowItWorksPage],
    providers: [provideRouter([]), { provide: Session, useValue: { account: signal(account) } }],
  });
  const fixture = TestBed.createComponent(HowItWorksPage);
  fixture.detectChanges();
  return fixture.nativeElement as HTMLElement;
}

describe('HowItWorksPage', () => {
  it('walks through the six steps in order and marks what is not built yet', () => {
    const el = render(null);
    const text = el.textContent ?? '';

    expect(el.querySelector('h1')?.textContent).toBe('One master resume. A tailored one for every job.');
    expect(Array.from(el.querySelectorAll('.step h2')).map((heading) => heading.textContent)).toEqual([
      'Upload your master resume',
      'Add a job: paste the text or the link',
      'Get a shorter resume made for that job',
      'See what is missing, and how to close it',
      'Connect your email, and the board keeps itself current',
      'Your dashboard shows where you are valued',
    ]);

    const next = el.querySelectorAll('.next');
    expect(next.length).toBe(1);
    expect(el.querySelector('.step')?.contains(next[0])).toBe(true);
    expect(next[0].textContent).toContain('Coming next');
    expect(next[0].textContent).toContain('Limmy');

    expect(text).toContain('LinkedIn, Indeed, and Workday links ask you to paste the text.');
    expect(text).toContain('Every job and school stays.');
    expect(text).toContain('a Vettyou estimate of how well the resume covers the posting, not an employer ATS score');
    expect(text).toContain('nothing changes until you confirm the message behind it');
    expect(text).toContain('which companies have not replied at all');
    expect(text).toContain('the Vettyou estimate of each resume when you sent it');
    expect(text).not.toContain('@');
    expect(text).not.toContain('Not sent yet');

    const art = Array.from(el.querySelectorAll('app-step-art'));
    expect(art.length).toBe(6);
    expect(art.every((picture) => picture.getAttribute('aria-hidden') === 'true')).toBe(true);
    expect(art.every((picture) => picture.textContent?.includes('Sample'))).toBe(true);
    expect(art[1].textContent).toContain('Paste job description');
    expect(art[1].querySelector('.create')?.textContent).toBe('Create new job');
    expect(art[2].querySelectorAll('.sheet')[0].querySelectorAll('i.hit').length).toBe(3);
    expect(Array.from(art[2].querySelectorAll('.sheet')[1].querySelectorAll('i')).slice(0, 3).every((line) => line.classList.contains('hit'))).toBe(true);
    expect(art[5].querySelectorAll('.weeks span').length).toBe(10);

    expect(el.querySelector('.cta a[href="/register"]')?.textContent).toBe('Create an account');
    expect(el.querySelector('.cta a[href="/different"]')?.textContent).toBe('Meet Limmy');
  });

  it('sends a signed-in visitor to their resume instead of sign-up', () => {
    const el = render({ id: 'u1', email: 'nurse@example.com' });

    expect(el.querySelector('.cta a[href="/resume"]')?.textContent).toBe('Upload your resume');
    expect(el.querySelector('.cta a[href="/jobs"]')?.textContent).toBe('Match a posting');
    expect(el.querySelector('a[href="/register"]')).toBeNull();
  });
});
