import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { MatchScore, PostingStatus } from './job-posting-api';
import { AiGeneration } from './ops-api';
import { ReadCheck, ResumeOrigin, WorkOnItem } from './tailored-resume-api';

/** `standard` prints saved lines chosen by rules; `ai` lets a model rewrite them, and Java checks the draft. */
export type PackageMode = 'standard' | 'ai';

export interface PostingSource {
  sourceUrl: string;
  provider: string;
  externalJobId: string;
  postingVersion: number;
  retrievalMethod: string;
  contentHash: string;
}

/** One Vettyou estimate and the formula behind it. */
export interface PackageMeasure {
  name: string;
  total: number | null;
  explanation: string;
  score: MatchScore;
  version: number | null;
  origin: ResumeOrigin | null;
}

/** Share of read-back checks one PDF passed. Not on the 0 to 100 match scale. */
export interface PackageReadability {
  passed: number;
  total: number;
  pages: number;
  checks: ReadCheck[];
  explanation: string;
  version: number;
}

export interface PackageVersion {
  id: string;
  version: number;
  origin: ResumeOrigin;
  createdAt: string;
  coverage: number | null;
  /** The version frozen when the application was marked applied. */
  sent: boolean;
}

export interface PackageAiRun {
  id: string;
  status: string;
  error: string;
  drafts: number;
  latestDraft: number | null;
  /** Draft versions already printed as resume versions. */
  printed: number[];
}

export interface PackageApplication {
  id: string;
  status: string;
  snappedAt: string | null;
  sentResumeId: string | null;
  sentResumeVersion: number | null;
  sentScore: number | null;
}

export interface PackageDocument {
  file: string;
  url: string;
  ready: boolean;
  note: string;
}

/** Everything generated for one posting. Reading it changes nothing. */
export interface ApplicationPackage {
  postingId: string;
  title: string;
  company: string;
  pay: string;
  status: PostingStatus;
  error: string;
  reader: string;
  matcher: string;
  source: PostingSource;
  qualification: PackageMeasure | null;
  coverage: PackageMeasure | null;
  readability: PackageReadability | null;
  versions: PackageVersion[];
  selectedResumeId: string | null;
  missing: WorkOnItem[];
  unconfirmedMatches: number;
  interview: { open: number; answered: number; dismissed: number; waiting: number; approved: number; rejected: number };
  evidenceChanged: boolean;
  staleReasons: string[];
  canRegenerate: boolean;
  aiAvailable: boolean;
  aiRun: PackageAiRun | null;
  application: PackageApplication | null;
  coverLetter: { id: string; title: string; status: string } | null;
  aiUsage: AiGeneration | null;
  documents: PackageDocument[];
  note: string;
}

@Injectable({ providedIn: 'root' })
export class ApplicationPackageApi {
  private readonly http = inject(HttpClient);

  get(postingId: string, resumeId = ''): Observable<ApplicationPackage> {
    return this.http.get<ApplicationPackage>(
      `/api/v1/jobs/${postingId}/package`,
      resumeId ? { params: { resume: resumeId } } : {},
    );
  }
}
