import { signal } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';

import { Session } from '../../../core/auth/session';
import { HallPlayer } from '../../../features/limmy/hall-player';
import { MascotChat } from './mascot-chat';

describe('MascotChat', () => {
  function render(account: { id: string; email: string } | null = null, path = '/') {
    const played: boolean[] = [];
    TestBed.configureTestingModule({
      imports: [MascotChat],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([{ path: '**', children: [] }]),
        { provide: Session, useValue: { account: signal(account), ready: signal(true), clear: () => undefined } },
        {
          provide: HallPlayer,
          useValue: {
            arm: () => undefined,
            stop: () => undefined,
            play: (_bytes: ArrayBuffer, hall: boolean) => {
              played.push(hall);
              return Promise.resolve();
            },
          },
        },
      ],
    });
    const router = TestBed.inject(Router);
    void router.navigateByUrl(path);
    const fixture = TestBed.createComponent(MascotChat);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement, played, http: TestBed.inject(HttpTestingController), router };
  }

  it('shows the greeting bubble and a labeled button while closed', () => {
    const { el } = render();
    const toggle = el.querySelector<HTMLButtonElement>('button.mascot')!;

    expect(el.querySelector('.bubble')?.textContent).toContain("Hi! I'm Limmy.");
    expect(toggle.getAttribute('aria-label')).toBe('Open the Vettyou helper');
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    expect(el.querySelector('[role="dialog"]')).toBeNull();
    expect(Array.from(el.querySelectorAll('.figure img')).map((img) => img.getAttribute('src'))).toEqual([
      'mascot/body.webp',
      'mascot/side-wave.webp',
      'mascot/side-rest.webp',
      'mascot/head.webp',
      'mascot/arm-wave.webp',
    ]);
  });

  it('opens, answers a typed question, and says it is not an AI', async () => {
    const { fixture, el } = render();
    el.querySelector<HTMLButtonElement>('button.mascot')!.click();
    fixture.detectChanges();
    await fixture.whenStable();

    const dialog = el.querySelector('[role="dialog"]')!;
    expect(dialog.textContent).toContain('Not an AI, not a person.');
    expect(el.querySelector('.bubble')).toBeNull();
    expect(document.activeElement?.id).toBe('mascot-question');

    const input = el.querySelector<HTMLInputElement>('#mascot-question')!;
    input.value = 'Is the score an ATS score?';
    input.dispatchEvent(new Event('input'));
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();

    const lines = [...el.querySelectorAll('.log li')].map((li) => li.textContent ?? '');
    expect(lines.length).toBe(3);
    expect(lines[1]).toContain('Is the score an ATS score?');
    expect(lines[2]).toContain('Vettyou estimate');
    expect(input.value).toBe('');
    expect(el.querySelector('.suggestions')).toBeNull();
  });

  it('answers a suggestion and ignores a blank question', () => {
    const { fixture, el } = render();
    el.querySelector<HTMLButtonElement>('button.mascot')!.click();
    fixture.detectChanges();

    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    expect(el.querySelectorAll('.log li').length).toBe(1);

    const chip = [...el.querySelectorAll<HTMLButtonElement>('.chip')].find((b) => b.textContent?.includes('Is it free?'))!;
    chip.click();
    fixture.detectChanges();
    expect(el.querySelector('.log li:last-child')?.textContent).toContain('free right now');
  });

  it('closes on Escape and returns focus to the mascot', () => {
    const { fixture, el } = render();
    const toggle = el.querySelector<HTMLButtonElement>('button.mascot')!;
    toggle.click();
    fixture.detectChanges();
    expect(toggle.getAttribute('aria-expanded')).toBe('true');

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    fixture.detectChanges();

    expect(el.querySelector('[role="dialog"]')).toBeNull();
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    expect(document.activeElement).toBe(toggle);
  });

  it('hides the corner helper on the full Limmy page', async () => {
    const { fixture, el, router } = render();
    expect(el.querySelector('button.mascot')).toBeTruthy();

    await router.navigateByUrl('/limmy');
    fixture.detectChanges();
    expect(el.querySelector('button.mascot')).toBeNull();
    expect(el.querySelector('.bubble')).toBeNull();
  });

  it('asks the signed-in Limmy and plays his voice', async () => {
    const { fixture, el, played, http } = render({ id: 'n1', email: 'nurse@example.com' });
    el.querySelector<HTMLButtonElement>('button.mascot')!.click();
    fixture.detectChanges();

    expect(el.textContent).toContain('says it out loud');
    expect(el.textContent).not.toContain('Not an AI');

    const input = el.querySelector<HTMLInputElement>('#mascot-question')!;
    input.value = 'What should I say about the ward?';
    input.dispatchEvent(new Event('input'));
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();

    const request = http.expectOne('/api/v1/limmy/chat');
    expect(request.request.body).toEqual({ message: 'What should I say about the ward?', earlier: [], threadId: null });
    request.flush({ reply: 'Say what you already saved about the ward.', audio: 'AQID', voice: 'hall', threadId: null });
    await fixture.whenStable();
    fixture.detectChanges();

    expect(el.textContent).toContain('Say what you already saved about the ward.');
    expect(el.textContent).not.toContain('AQID');
    expect(played).toEqual([true]);
    expect(el.querySelector('button.mascot')?.classList).not.toContain('speaking');
    http.verify();
  });
});
