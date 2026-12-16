import { Component, signal } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Account } from '../../core/auth/auth-api';
import { Session } from '../../core/auth/session';
import { Shell } from './shell';

@Component({ template: '' })
class Blank {}

async function render(account: Account | null) {
  await TestBed.configureTestingModule({
    imports: [Shell],
    providers: [
      provideRouter([{ path: '**', component: Blank }]),
      provideHttpClient(),
      provideHttpClientTesting(),
      { provide: Session, useValue: { account: signal(account), ready: signal(true) } },
    ],
  }).compileComponents();
  const fixture = TestBed.createComponent(Shell);
  fixture.detectChanges();
  const el = fixture.nativeElement as HTMLElement;
  const links = () => Array.from(el.querySelectorAll('nav a')).map((link) => link.textContent?.trim());
  return { fixture, el, links };
}

describe('Shell', () => {
  it('lists Help signed out, and folds the links behind Menu until one is followed', async () => {
    const { fixture, el, links } = await render(null);
    expect(links()).toEqual(['Help', 'Meet Limmy', 'Log in', 'Create an account']);

    const menu = el.querySelector('button.menu') as HTMLButtonElement;
    expect(menu.getAttribute('aria-expanded')).toBe('false');
    menu.click();
    fixture.detectChanges();
    expect(menu.getAttribute('aria-expanded')).toBe('true');
    expect(el.querySelector('#site-links')?.classList).toContain('open');

    (el.querySelector('#site-links a[href="/how-it-works"]') as HTMLAnchorElement).click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(menu.getAttribute('aria-expanded')).toBe('false');
    expect(el.querySelector('#site-links')?.classList).not.toContain('open');
  });

  it('closes Menu with Escape and returns focus to it', async () => {
    const { fixture, el } = await render(null);
    const menu = el.querySelector('button.menu') as HTMLButtonElement;
    menu.click();
    fixture.detectChanges();

    const link = el.querySelector('#site-links a') as HTMLAnchorElement;
    link.focus();
    link.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    fixture.detectChanges();
    expect(menu.getAttribute('aria-expanded')).toBe('false');
    expect(document.activeElement).toBe(menu);
  });

  it('puts Career Library and Connect email in the signed-in rail, with Help by Account', async () => {
    const { el, links } = await render({ id: 'u1', email: 'welder@example.com' });
    expect(links().slice(0, 5)).toEqual(['Home', 'Career Library', 'Connect email', 'Meet Limmy', 'Limmy']);
    expect(el.querySelector('.rail-foot a[href="/how-it-works"]')?.textContent).toBe('Help');
    expect(el.querySelector('button.menu')).toBeNull();
    expect(el.textContent).not.toContain('ATS global');
  });
});
