import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Injectable, InjectionToken, inject, signal } from '@angular/core';
import { TimeoutError, catchError, finalize, retry, throwError, timeout, timer } from 'rxjs';

/** How long one safe request may wait while the free server wakes. The measured wake was about 120 seconds. */
export const STARTUP_TIMEOUT_MS = new InjectionToken<number>('STARTUP_TIMEOUT_MS', {
  factory: () => 150_000,
});

/** Extra attempts after a wake failure. Only GET and HEAD are retried. */
export const STARTUP_RETRIES = new InjectionToken<number>('STARTUP_RETRIES', {
  factory: () => 2,
});

export const STARTUP_RETRY_MS = new InjectionToken<number>('STARTUP_RETRY_MS', {
  factory: () => 1_500,
});

const SLOW_AFTER_MS = 2_000;

@Injectable({ providedIn: 'root' })
export class Startup {
  private pending = 0;

  private slowTimer: ReturnType<typeof setTimeout> | null = null;

  readonly slow = signal(false);

  readonly failed = signal('');

  begin(): void {
    this.pending += 1;
    this.failed.set('');
    if (this.pending === 1) {
      this.slowTimer = setTimeout(() => {
        if (this.pending > 0) {
          this.slow.set(true);
        }
      }, SLOW_AFTER_MS);
    }
  }

  end(): void {
    this.pending = Math.max(0, this.pending - 1);
    if (this.pending === 0) {
      if (this.slowTimer) {
        clearTimeout(this.slowTimer);
        this.slowTimer = null;
      }
      this.slow.set(false);
    }
  }

  fail(safe: boolean): void {
    this.failed.set(
      safe
        ? 'The server did not finish starting. Refresh the page to try again.'
        : 'This action was not saved. The server is still starting. Try again when the page has loaded.',
    );
  }

  message(): string {
    if (this.failed()) {
      return this.failed();
    }
    if (this.slow()) {
      return 'Vettyou is starting. The free server sleeps when it is idle, and waking it takes about two minutes.';
    }
    return '';
  }
}

export function serverWaking(error: unknown): boolean {
  if (error instanceof TimeoutError) {
    return true;
  }
  if (!(error instanceof HttpErrorResponse)) {
    return false;
  }
  if (error.status === 0 || error.status === 504) {
    return true;
  }
  if (error.status === 502 || error.status === 503) {
    const body = error.error as { code?: unknown } | null;
    return !(body && typeof body === 'object' && typeof body.code === 'string');
  }
  return false;
}

export function safeMethod(method: string): boolean {
  return method === 'GET' || method === 'HEAD';
}

export const startupInterceptor: HttpInterceptorFn = (request, next) => {
  const startup = inject(Startup);
  const limit = inject(STARTUP_TIMEOUT_MS);
  const retries = inject(STARTUP_RETRIES);
  const pause = inject(STARTUP_RETRY_MS);
  const safe = safeMethod(request.method);
  startup.begin();
  const attempt = next(request).pipe(timeout(limit));
  const call = safe
    ? attempt.pipe(
        retry({
          count: retries,
          delay: (error) => {
            if (!serverWaking(error)) {
              return throwError(() => error);
            }
            return timer(pause);
          },
        }),
      )
    : attempt;
  return call.pipe(
    catchError((error: unknown) => {
      if (serverWaking(error)) {
        startup.fail(safe);
      }
      return throwError(() => error);
    }),
    finalize(() => startup.end()),
  );
};
