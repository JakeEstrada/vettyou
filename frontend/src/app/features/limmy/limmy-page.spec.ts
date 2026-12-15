import { signal } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Session } from '../../core/auth/session';
import { HallPlayer } from './hall-player';
import { LimmyPage } from './limmy-page';

describe('LimmyPage', () => {
  it('sends the message, shows the reply, and does not print the audio', async () => {
    const played: boolean[] = [];
    await TestBed.configureTestingModule({
      imports: [LimmyPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: Session, useValue: { account: signal({ id: 'n1', email: 'nurse@example.com' }), ready: signal(true), clear: () => undefined } },
        { provide: HallPlayer, useValue: { arm: () => undefined, play: (_bytes: ArrayBuffer, hall: boolean) => { played.push(hall); return Promise.resolve(); }, stop: () => undefined } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(LimmyPage);
    const http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-mood]')?.getAttribute('data-mood')).toBe('idle');
    expect(fixture.nativeElement.textContent).toContain('Limmy is here.');
    expect(fixture.nativeElement.textContent).toContain('This is not your resume');

    fixture.componentInstance.draft.setValue('What is the score?');
    fixture.componentInstance.send();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-mood]')?.getAttribute('data-mood')).toBe('think');
    const request = http.expectOne('/api/v1/limmy/chat');
    expect(request.request.body).toEqual({ message: 'What is the score?', earlier: [] });
    request.flush({ reply: 'It is a Vettyou estimate.', audio: 'AQID', voice: 'hall' });
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('What is the score?');
    expect(text).toContain('It is a Vettyou estimate.');
    expect(text).not.toContain('AQID');
    expect(played).toEqual([true]);
    expect(fixture.nativeElement.querySelector('[data-mood]')?.getAttribute('data-mood')).toBe('idle');
    http.verify();
  });

  it('sends when Enter is pressed and leaves Shift+Enter alone', async () => {
    await TestBed.configureTestingModule({
      imports: [LimmyPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: Session, useValue: { account: signal({ id: 'n1', email: 'nurse@example.com' }), ready: signal(true), clear: () => undefined } },
        { provide: HallPlayer, useValue: { arm: () => undefined, play: () => Promise.resolve(), stop: () => undefined } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(LimmyPage);
    const http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    const page = fixture.componentInstance;

    page.draft.setValue('Hello there');
    const shift = new KeyboardEvent('keydown', { key: 'Enter', shiftKey: true, cancelable: true });
    page.onEnter(shift);
    http.expectNone('/api/v1/limmy/chat');

    const enter = new KeyboardEvent('keydown', { key: 'Enter', cancelable: true });
    page.onEnter(enter);
    expect(enter.defaultPrevented).toBe(true);
    const request = http.expectOne('/api/v1/limmy/chat');
    expect(request.request.body).toEqual({ message: 'Hello there', earlier: [] });
    request.flush({ reply: 'Hello.', audio: null, voice: 'text' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('his voice did not come back');
    http.verify();
  });

  it('explains when this browser cannot hear the microphone', async () => {
    await TestBed.configureTestingModule({
      imports: [LimmyPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: Session, useValue: { account: signal({ id: 'n1', email: 'nurse@example.com' }), ready: signal(true), clear: () => undefined } },
        { provide: HallPlayer, useValue: { arm: () => undefined, play: () => Promise.resolve(), stop: () => undefined } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(LimmyPage);
    fixture.detectChanges();
    const browser = window as Window & { SpeechRecognition?: unknown; webkitSpeechRecognition?: unknown };
    const saved = [browser.SpeechRecognition, browser.webkitSpeechRecognition];
    browser.SpeechRecognition = undefined;
    browser.webkitSpeechRecognition = undefined;
    const talk = [...fixture.nativeElement.querySelectorAll('button')].find((button) => button.textContent?.includes('Talk'));
    talk?.click();
    fixture.detectChanges();
    browser.SpeechRecognition = saved[0];
    browser.webkitSpeechRecognition = saved[1];
    expect(fixture.nativeElement.textContent).toContain('cannot hear you');
  });

  it('asks a signed-out visitor to log in', async () => {
    await TestBed.configureTestingModule({
      imports: [LimmyPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: Session, useValue: { account: signal(null), ready: signal(true), clear: () => undefined } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(LimmyPage);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Log in');
  });
});
