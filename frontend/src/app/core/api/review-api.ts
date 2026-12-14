import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export interface ReviewItem {
  source: 'claim' | 'knowledge';
  id: string;
  label: string;
  text: string;
  detail: string;
}

@Injectable({ providedIn: 'root' })
export class ReviewApi {
  private readonly http = inject(HttpClient);

  pending(): Observable<ReviewItem[]> {
    return this.http.get<ReviewItem[]>('/api/v1/review');
  }

  decide(item: ReviewItem, decision: 'approved' | 'rejected'): Observable<unknown> {
    const path = item.source === 'claim' ? `/api/v1/evidence/${item.id}/decision` : `/api/v1/knowledge/${item.id}/decision`;
    return this.http.post(path, { decision });
  }
}
