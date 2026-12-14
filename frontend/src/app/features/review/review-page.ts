import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';

import { ReviewApi, ReviewItem } from '../../core/api/review-api';
import { messageOf } from '../../core/auth/session';

@Component({
  selector: 'app-review-page',
  templateUrl: './review-page.html',
  styleUrl: './review-page.scss',
})
export class ReviewPage {
  private readonly api = inject(ReviewApi);

  readonly items = signal<ReviewItem[]>([]);

  readonly loading = signal(true);

  readonly missing = signal(false);

  readonly error = signal('');

  constructor() {
    this.reload();
  }

  reload(): void {
    this.api.pending().subscribe({
      next: (items) => {
        this.items.set(items);
        this.loading.set(false);
        this.missing.set(false);
      },
      error: (error: unknown) => {
        this.loading.set(false);
        if (error instanceof HttpErrorResponse && error.status === 401) {
          this.missing.set(true);
        } else {
          this.error.set(messageOf(error));
        }
      },
    });
  }

  decide(item: ReviewItem, decision: 'approved' | 'rejected'): void {
    this.error.set('');
    this.api.decide(item, decision).subscribe({
      next: () => this.items.update((items) => items.filter((row) => row.id !== item.id)),
      error: (error: unknown) => this.error.set(messageOf(error)),
    });
  }
}
