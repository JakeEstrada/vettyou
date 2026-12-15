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

    fixture.componentInstance.draft.setValue('What is the score?');
    fixture.componentInstance.send();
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
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Log in');
  });
});
