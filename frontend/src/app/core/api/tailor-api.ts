import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';

export interface CitedLine {
  sourceId: string;
  text: string;
}

export interface MatchRow {
  id: string;
  group: string;
  text: string;
  quote: string;
  support: string;
  explanation: string;
  evidence: CitedLine[];
  nearest: CitedLine[];
}

export interface Coverage {
  supported: number;
  partial: number;
  missing: number;
  earned: number | null;
  possible: number | null;
}

export interface Scoreboard {
  required: Coverage;
  preferred: Coverage;
}

export interface Finding {
  id: string;
  kind: string;
  bulletId: string;
  requirementId: string;
  sourceIds: string[];
  correction: string;
}

export interface DraftBullet {
  id: string;
  employer: string;
  title: string;
  dates: string;
  text: string;
  sourceIds: string[];
}

export interface DraftView {
  version: number;
  origin: string;
  bullets: DraftBullet[];
  findings: Finding[];
  records: Scoreboard | null;
  draft: Scoreboard | null;
  createdAt: string;
}

export interface TailorRun {
  id: string;
  postingId: string;
  status: string;
  error: string;
  matches: MatchRow[];
  /** Vettyou estimate from the match alone; null until matching finishes. */
  records: Scoreboard | null;
  drafts: DraftView[];
  createdAt: string;
  updatedAt: string;
}

@Injectable({ providedIn: 'root' })
export class TailorApi {
  private readonly http = inject(HttpClient);

  /** Starts a run, or returns the one already working on this posting. */
  start(postingId: string): Observable<TailorRun> {
    return this.http.post<TailorRun>(`/api/v1/jobs/${postingId}/tailor-runs`, {});
  }

  /** The newest run for this posting, or null when there is none. */
  latest(postingId: string): Observable<TailorRun | null> {
    return this.http
      .get<TailorRun>(`/api/v1/jobs/${postingId}/tailor-runs/latest`, { observe: 'response' })
      .pipe(map((response) => (response.status === 204 ? null : response.body)));
  }

  /** Stops a working run and keeps what already finished. */
  cancel(id: string): Observable<TailorRun> {
    return this.http.post<TailorRun>(`/api/v1/tailor-runs/${id}/cancel`, {});
  }

  /** Picks a failed run up from its last finished step. */
  retry(id: string): Observable<TailorRun> {
    return this.http.post<TailorRun>(`/api/v1/tailor-runs/${id}/retry`, {});
  }

  get(id: string): Observable<TailorRun> {
    return this.http.get<TailorRun>(`/api/v1/tailor-runs/${id}`);
  }

  write(id: string): Observable<TailorRun> {
    return this.http.post<TailorRun>(`/api/v1/tailor-runs/${id}/drafts`, {});
  }

  edit(id: string, bullets: DraftBullet[]): Observable<TailorRun> {
    return this.http.put<TailorRun>(`/api/v1/tailor-runs/${id}/drafts`, { bullets });
  }

  review(id: string, version: number): Observable<TailorRun> {
    return this.http.post<TailorRun>(`/api/v1/tailor-runs/${id}/drafts/${version}/review`, {});
  }
}
