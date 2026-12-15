import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export interface LimmyTurn {
  from: 'you' | 'limmy';
  text: string;
}

export interface LimmyReply {
  reply: string;
  audio: string | null;
  voice: 'hall' | 'text';
}

@Injectable({ providedIn: 'root' })
export class LimmyApi {
  private readonly http = inject(HttpClient);

  chat(message: string, earlier: LimmyTurn[]): Observable<LimmyReply> {
    return this.http.post<LimmyReply>('/api/v1/limmy/chat', { message, earlier });
  }
}
