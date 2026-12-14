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

export interface AiUsage {
  priceVersion: string;
  note: string;
  calls: number;
  failed: number;
  promptTokens: number;
  completionTokens: number;
  estimatedCostMicros: number | null;
  retries: number;
  validationFailures: number;
  steps: {
    promptVersion: string;
    calls: number;
    failed: number;
    promptTokens: number;
    completionTokens: number;
  }[];
  recent: {
    id: string;
    provider: string;
    model: string;
    promptVersion: string;
    kind: string;
    status: string;
    promptTokens: number | null;
    completionTokens: number | null;
    estimatedCostMicros: number | null;
    durationMs: number;
    retries: number;
    validationFailures: number;
    errorCode: string;
    createdAt: string;
  }[];
}

@Injectable({ providedIn: 'root' })
export class OpsApi {
  private readonly http = inject(HttpClient);

  snapshot(): Observable<OpsSnapshot> {
    return this.http.get<OpsSnapshot>('/api/v1/ops');
  }

  usage(): Observable<AiUsage> {
    return this.http.get<AiUsage>('/api/v1/ops/ai');
  }
}
