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

/** Model calls behind one stage of one generation, such as `posting_read` or `tailor_write`. */
export interface AiStage {
  stage: string;
  calls: number;
  promptTokens: number;
  completionTokens: number;
  estimatedCostMicros: number | null;
  modelMs: number;
  validationFailures: number;
}

/** Every model call made for one posting. `spanMs` runs from the first call's start to the last call's end. */
export interface AiGeneration {
  postingId: string;
  tailorRuns: number;
  calls: number;
  failed: number;
  promptTokens: number;
  completionTokens: number;
  estimatedCostMicros: number | null;
  embeddingCostMicros: number | null;
  retryCostMicros: number | null;
  retries: number;
  validationFailures: number;
  modelMs: number;
  spanMs: number;
  firstAt: string;
  lastAt: string;
  stages: AiStage[];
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
  /** The 20 most recent generations, across accounts, with no account id. */
  generations: AiGeneration[];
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

  accounts(): Observable<AccountDirectory> {
    return this.http.get<AccountDirectory>('/api/v1/ops/accounts');
  }
}

/** Every account on this server. `id` is the tenant id. No password, phone, resume, or mail. */
export interface AccountDirectory {
  accounts: {
    id: string;
    email: string;
    createdAt: string;
    displayName: string | null;
    hasPassword: boolean;
    providers: string[];
  }[];
}
