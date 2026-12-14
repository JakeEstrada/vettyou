import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export type LearningImportance = 'required' | 'preferred';

export type LearningStatus = 'interested' | 'learning' | 'practicing' | 'completed';

export interface LearningGap {
  skill: string;
  importance: LearningImportance;
  postings: number;
  mark: LearningStatus | null;
}

export interface LearningBoard {
  gaps: LearningGap[];
  note: string;
}

@Injectable({ providedIn: 'root' })
export class LearningApi {
  private readonly http = inject(HttpClient);

  board(): Observable<LearningBoard> {
    return this.http.get<LearningBoard>('/api/v1/learning');
  }

  mark(skill: string, importance: LearningImportance, status: LearningStatus): Observable<LearningGap> {
    return this.http.put<LearningGap>('/api/v1/learning', { skill, importance, status });
  }
}
