import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export interface KnowledgeInput {
  sourceType: string;
  employer: string;
  title: string;
  startDate: string | null;
  endDate: string | null;
  originalText: string;
  technologies: string;
  setting?: string | null;
}

export interface KnowledgeEntry extends KnowledgeInput {
  id: string;
  setting?: string | null;
  normalizedText: string;
  status: 'candidate' | 'approved' | 'rejected';
  contentHash: string;
  createdAt: string;
  updatedAt: string;
}

@Injectable({ providedIn: 'root' })
export class KnowledgeApi {
  private readonly http = inject(HttpClient);

  list(): Observable<KnowledgeEntry[]> {
    return this.http.get<KnowledgeEntry[]>('/api/v1/knowledge');
  }

  create(body: KnowledgeInput): Observable<KnowledgeEntry> {
    return this.http.post<KnowledgeEntry>('/api/v1/knowledge', body);
  }

  save(id: string, body: KnowledgeInput): Observable<KnowledgeEntry> {
    return this.http.put<KnowledgeEntry>(`/api/v1/knowledge/${id}`, body);
  }

  decide(id: string, decision: 'approved' | 'rejected'): Observable<KnowledgeEntry> {
    return this.http.post<KnowledgeEntry>(`/api/v1/knowledge/${id}/decision`, { decision });
  }

  remove(id: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/knowledge/${id}`);
  }
}
