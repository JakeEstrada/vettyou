import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export interface OpsSnapshot {
  queue: {
    queued: number;
    running: number;
    dead: number;
    oldestQueuedSeconds: number | null;
    doneLastHour: number;
    p50Ms: number | null;
    p95Ms: number | null;
  };
  kinds: { kind: string; queued: number; running: number }[];
  processes: {
    role: string;
    heapUsedMb: number;
    heapMaxMb: number;
    rssMb: number | null;
    cpuLoad: number | null;
    poolActive: number;
    poolIdle: number;
    poolWaiting: number;
    poolMax: number;
    inFlight: number;
  }[];
  provider: { name: string; inUse: number; maxInFlight: number };
  guidelines: { id: string; status: string; reading: string; guideline: string }[];
}

@Injectable({ providedIn: 'root' })
export class OpsApi {
  private readonly http = inject(HttpClient);

  snapshot(): Observable<OpsSnapshot> {
    return this.http.get<OpsSnapshot>('/api/v1/ops');
  }
}
