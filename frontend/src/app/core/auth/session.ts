import { HttpErrorResponse } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';

import { Account, AuthApi, Credentials } from './auth-api';

@Injectable({ providedIn: 'root' })
export class Session {
  private readonly api = inject(AuthApi);

  readonly account = signal<Account | null | undefined>(undefined);

  readonly ready = computed(() => this.account() !== undefined);

  constructor() {
    this.refresh();
  }

  refresh(): void {
    this.api.me().subscribe({
      next: (account) => this.account.set(account),
      error: () => this.account.set(null),
    });
  }

  register(body: Credentials): Observable<Account> {
    return this.api.register(body).pipe(tap((account) => this.signedIn(account)));
  }

  login(body: Credentials): Observable<Account> {
    return this.api.login(body).pipe(tap((account) => this.signedIn(account)));
  }

  signOut(): Observable<void> {
    return this.api.logout().pipe(tap(() => this.account.set(null)));
  }

  /** The browser came back from a provider with a session cookie already set. */
  adopt(account: Account): void {
    this.account.set(account);
  }

  /** The session cookie is gone. */
  clear(): void {
    this.account.set(null);
  }

  /** Set before the refresh returns, so the next page never sees the signed-out state. */
  private signedIn(account: Account): void {
    this.account.set(account);
    this.refresh();
  }
}

/** True when there is no API at all (local process down, or the Vercel UI with no Java host). */
export function apiUnreachable(error: unknown): boolean {
  if (!(error instanceof HttpErrorResponse)) {
    return false;
  }
  if (error.status === 0 || error.status === 404 || error.status === 502 || error.status === 503) {
    return true;
  }
  const body = error.error as { text?: string } | string | null;
  const text = typeof body === 'string' ? body : body?.text;
  return typeof text === 'string' && /<!doctype|<html/i.test(text);
}

export function messageOf(error: unknown): string {
  if (error instanceof HttpErrorResponse && typeof error.error?.code === 'string' && typeof error.error?.message === 'string') {
    return error.error.message;
  }
  if (error instanceof HttpErrorResponse && (error.status === 0 || error.status === 502 || error.status === 503 || error.status === 504)) {
    return 'The server is still starting. Wait a moment and try again.';
  }
  if (apiUnreachable(error)) {
    return 'Could not reach the Vettyou API.';
  }
  if (error instanceof HttpErrorResponse && typeof error.error?.message === 'string') {
    return error.error.message;
  }
  return 'Something went wrong. Try again.';
}

export function fieldErrorsOf(error: unknown): { field: string; message: string }[] {
  if (error instanceof HttpErrorResponse && Array.isArray(error.error?.fieldErrors)) {
    return error.error.fieldErrors;
  }
  return [];
}
