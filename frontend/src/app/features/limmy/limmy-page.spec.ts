import { signal } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Session } from '../../core/auth/session';
import { HallPlayer } from './hall-player';
import { LimmyPage } from './limmy-page';

describe('LimmyPage', () => {
  it('keeps the cockpit open, floats a reply, and can open previous messages', async () => {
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

    http.expectOne('/api/v1/limmy/projects').flush([]);
    http.expectOne('/api/v1/limmy/threads').flush([]);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-mood]')?.getAttribute('data-mood')).toBe('idle');
    expect(fixture.nativeElement.textContent).toContain('Limmy is here.');
    expect(fixture.nativeElement.textContent).not.toContain('Talk with Limmy');
    expect(fixture.nativeElement.textContent).not.toContain('This is not your resume');
    expect(fixture.nativeElement.querySelector('a.home-link')?.getAttribute('href')).toBe('/');
    expect(fixture.nativeElement.querySelector('video.lounge-video')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('#limmy-message')).toBeTruthy();

    fixture.componentInstance.draft.setValue('What is the score?');
    fixture.componentInstance.send();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-mood]')?.getAttribute('data-mood')).toBe('think');
    expect(fixture.nativeElement.textContent).toContain('What is the score?');
    const create = http.expectOne('/api/v1/limmy/threads');
    expect(create.request.body).toEqual({ projectId: null, title: 'New chat' });
    create.flush({
      id: 't1',
      projectId: null,
      title: 'New chat',
      createdAt: '2026-03-16T00:00:00Z',
      updatedAt: '2026-03-16T00:00:00Z',
    });
    const request = http.expectOne('/api/v1/limmy/chat');
    expect(request.request.body).toEqual({ message: 'What is the score?', earlier: [], threadId: 't1' });
    request.flush({ reply: 'It is a Vettyou estimate.', audio: 'AQID', voice: 'hall', threadId: 't1' });
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('What is the score?');
    expect(text).toContain('It is a Vettyou estimate.');
    expect(text).not.toContain('AQID');
    expect(played).toEqual([true]);
    expect(fixture.nativeElement.querySelector('[data-mood]')?.getAttribute('data-mood')).toBe('idle');

    const history = [...fixture.nativeElement.querySelectorAll('button')].find((button) =>
      button.textContent?.includes('Previous messages'),
    );
    history?.click();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Previous messages');
    expect(fixture.nativeElement.querySelector('.history')).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('It is a Vettyou estimate.');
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
    http.expectOne('/api/v1/limmy/projects').flush([]);
    http.expectOne('/api/v1/limmy/threads').flush([]);
    await fixture.whenStable();
    const page = fixture.componentInstance;

    page.draft.setValue('Hello there');
    const shift = new KeyboardEvent('keydown', { key: 'Enter', shiftKey: true, cancelable: true });
    page.onEnter(shift);
    http.expectNone('/api/v1/limmy/chat');

    const enter = new KeyboardEvent('keydown', { key: 'Enter', cancelable: true });
    page.onEnter(enter);
    expect(enter.defaultPrevented).toBe(true);
    const create = http.expectOne('/api/v1/limmy/threads');
    create.flush({
      id: 't2',
      projectId: null,
      title: 'New chat',
      createdAt: '2026-03-16T00:00:00Z',
      updatedAt: '2026-03-16T00:00:00Z',
    });
    const request = http.expectOne('/api/v1/limmy/chat');
    expect(request.request.body).toEqual({ message: 'Hello there', earlier: [], threadId: 't2' });
    request.flush({ reply: 'Hello.', audio: null, voice: 'text', threadId: 't2' });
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
    const http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('/api/v1/limmy/projects').flush([]);
    http.expectOne('/api/v1/limmy/threads').flush([]);
    await fixture.whenStable();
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
    http.verify();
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
    const http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Log in');
    http.verify();
  });
});
