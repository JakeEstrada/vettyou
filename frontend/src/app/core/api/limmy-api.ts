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
  threadId: string | null;
}

export interface LimmyProject {
  id: string;
  name: string;
  createdAt: string;
  updatedAt: string;
}

export interface LimmyThreadSummary {
  id: string;
  projectId: string | null;
  title: string;
  createdAt: string;
  updatedAt: string;
}

export interface LimmyMessage {
  id: string;
  from: 'you' | 'limmy';
  text: string;
  createdAt: string;
}

export interface LimmyThreadDetail extends LimmyThreadSummary {
  messages: LimmyMessage[];
}

@Injectable({ providedIn: 'root' })
export class LimmyApi {
  private readonly http = inject(HttpClient);

  listProjects(): Observable<LimmyProject[]> {
    return this.http.get<LimmyProject[]>('/api/v1/limmy/projects');
  }

  createProject(name: string): Observable<LimmyProject> {
    return this.http.post<LimmyProject>('/api/v1/limmy/projects', { name });
  }

  listThreads(projectId?: string | null): Observable<LimmyThreadSummary[]> {
    const params = projectId ? `?projectId=${encodeURIComponent(projectId)}` : '';
    return this.http.get<LimmyThreadSummary[]>(`/api/v1/limmy/threads${params}`);
  }

  createThread(projectId?: string | null, title = 'New chat'): Observable<LimmyThreadSummary> {
    return this.http.post<LimmyThreadSummary>('/api/v1/limmy/threads', {
      projectId: projectId ?? null,
      title,
    });
  }

  getThread(threadId: string): Observable<LimmyThreadDetail> {
    return this.http.get<LimmyThreadDetail>(`/api/v1/limmy/threads/${threadId}`);
  }

  deleteThread(threadId: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/limmy/threads/${threadId}`);
  }

  chat(message: string, earlier: LimmyTurn[], threadId?: string | null): Observable<LimmyReply> {
    return this.http.post<LimmyReply>('/api/v1/limmy/chat', {
      message,
      earlier,
      threadId: threadId ?? null,
    });
  }
}
