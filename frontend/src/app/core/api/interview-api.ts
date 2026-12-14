import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export interface InterviewQuestion {
  id: string;
  postingId: string;
  requirementId: string;
  requirementText: string;
  support: 'partial' | 'missing';
  question: string;
  status: 'open' | 'answered' | 'dismissed';
  setting: string | null;
  knowledgeEntryId: string | null;
  knowledgeStatus: string | null;
}

export interface InterviewAnswer {
  setting: 'professional' | 'academic' | 'personal' | 'theoretical';
  originalText: string;
}

@Injectable({ providedIn: 'root' })
export class InterviewApi {
  private readonly http = inject(HttpClient);

  list(postingId: string): Observable<InterviewQuestion[]> {
    return this.http.get<InterviewQuestion[]>(`/api/v1/jobs/${postingId}/interview`);
  }

  open(postingId: string): Observable<InterviewQuestion[]> {
    return this.http.post<InterviewQuestion[]>(`/api/v1/jobs/${postingId}/interview`, {});
  }

  answer(postingId: string, questionId: string, body: InterviewAnswer): Observable<InterviewQuestion> {
    return this.http.post<InterviewQuestion>(`/api/v1/jobs/${postingId}/interview/${questionId}/answers`, body);
  }

  dismiss(postingId: string, questionId: string): Observable<InterviewQuestion> {
    return this.http.post<InterviewQuestion>(`/api/v1/jobs/${postingId}/interview/${questionId}/dismissal`, {});
  }
}
