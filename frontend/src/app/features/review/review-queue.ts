import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, output, signal } from '@angular/core';

import { ReviewApi, ReviewItem } from '../../core/api/review-api';
import { messageOf } from '../../core/auth/session';

/** Lines waiting for approval. Shows nothing when none are waiting. */
@Component({
  selector: 'app-review-queue',
  templateUrl: './review-queue.html',
  styleUrl: './review-queue.scss',
})
export class ReviewQueue {
  private readonly api = inject(ReviewApi);

  readonly decided = output<void>();

  readonly items = signal<ReviewItem[]>([]);

  readonly error = signal('');

  constructor() {
    this.reload();
  }

  reload(): void {
    this.api.pending().subscribe({
      next: (items) => this.items.set(items),
      error: (error: unknown) => {
        if (!(error instanceof HttpErrorResponse && error.status === 401)) {
          this.error.set(messageOf(error));
        }
      },
    });
  }

  decide(item: ReviewItem, decision: 'approved' | 'rejected'): void {
    this.error.set('');
    this.api.decide(item, decision).subscribe({
      next: () => {
        this.items.update((items) => items.filter((row) => row.id !== item.id));
        this.decided.emit();
      },
      error: (error: unknown) => this.error.set(messageOf(error)),
    });
  }
}
