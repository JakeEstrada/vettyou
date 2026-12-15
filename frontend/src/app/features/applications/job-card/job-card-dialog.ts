import { DOCUMENT } from '@angular/common';
import {
  afterNextRender,
  Component,
  computed,
  DestroyRef,
  effect,
  ElementRef,
  inject,
  input,
  output,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { map, of, Subscription, switchMap } from 'rxjs';

import { JobApplication } from '../../../core/api/applications-api';
import { JobPostingApi } from '../../../core/api/job-posting-api';
import { ApplicationMail, MailApi } from '../../../core/api/mail-api';
import { TailoredResume, TailoredResumeApi, TailoredResumeSummary } from '../../../core/api/tailored-resume-api';
import { messageOf } from '../../../core/auth/session';
import { JobCard } from './job-card';
import { CardPart, CardPosting, CardTab, JobCardView, pickVersion, resumeOf } from './job-card-data';

interface ResumeFiles {
  versions: TailoredResumeSummary[];
  full: TailoredResume;
}

/** The job card as a modal over the Applications list. Loads the parts this application links to. */
@Component({
  selector: 'app-job-card-dialog',
  imports: [JobCard],
  templateUrl: './job-card-dialog.html',
  styleUrl: './job-card-dialog.scss',
})
export class JobCardDialog {
  private readonly mailApi = inject(MailApi);

  private readonly resumes = inject(TailoredResumeApi);

  private readonly postings = inject(JobPostingApi);

  readonly application = input.required<JobApplication>();

  readonly tab = signal<CardTab>('overview');

  readonly closed = output<void>();

  readonly changed = output<JobApplication>();

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  private readonly mail = signal<ApplicationMail | null | undefined>(undefined);

  private readonly files = signal<ResumeFiles | null | undefined>(undefined);

  private readonly posting = signal<CardPosting | null | undefined>(undefined);

  private readonly errors = signal<Partial<Record<CardPart, string>>>({});

  private readonly id = computed(() => this.application().id);

  private loads = new Subscription();

  private pressedOutside = false;

  readonly view = computed<JobCardView>(() => {
    const files = this.files();
    return {
      application: this.application(),
      mail: this.mail(),
      resume: files ? resumeOf(this.application(), files.versions, files.full) : files,
      posting: this.posting(),
      errors: this.errors(),
    };
  });

  constructor() {
    const opener = inject(DOCUMENT).activeElement;
    effect(() => {
      this.id();
      untracked(() => this.load(this.application()));
    });
    afterNextRender(() => {
      const element = this.dialog().nativeElement;
      if (typeof element.showModal === 'function') {
        if (!element.open) {
          element.showModal();
        }
      } else {
        element.setAttribute('open', '');
      }
    });
    inject(DestroyRef).onDestroy(() => {
      this.loads.unsubscribe();
      if (opener instanceof HTMLElement && opener.isConnected) {
        opener.focus();
      }
    });
  }

  close(): void {
    this.closed.emit();
  }

  onCancel(event: Event): void {
    event.preventDefault();
    this.close();
  }

  onPress(event: MouseEvent): void {
    this.pressedOutside = event.target === this.dialog().nativeElement;
  }

  onClick(event: MouseEvent): void {
    if (this.pressedOutside && event.target === this.dialog().nativeElement) {
      this.close();
    }
    this.pressedOutside = false;
  }

  private load(item: JobApplication): void {
    this.loads.unsubscribe();
    this.loads = new Subscription();
    this.mail.set(undefined);
    this.files.set(undefined);
    this.posting.set(undefined);
    this.errors.set({});
    this.loads.add(
      this.mailApi.forApplication(item.id).subscribe({
        next: (mail) => this.mail.set(mail),
        error: (error: unknown) => {
          this.mail.set(null);
          this.fail('mail', error);
        },
      }),
    );
    const postingId = item.postingId;
    if (!postingId) {
      this.files.set(null);
      this.posting.set(null);
      return;
    }
    this.loads.add(
      this.resumes
        .list(postingId)
        .pipe(
          switchMap((versions) => {
            const picked = pickVersion(item, versions);
            return picked
              ? this.resumes.get(postingId, picked.id).pipe(map((full) => ({ versions, full })))
              : of(null);
          }),
        )
        .subscribe({
          next: (files) => this.files.set(files),
          error: (error: unknown) => {
            this.files.set(null);
            this.fail('resume', error);
          },
        }),
    );
    this.loads.add(
      this.postings.get(postingId).subscribe({
        next: (posting) => this.posting.set({ body: posting.body, sourceUrl: posting.sourceUrl ?? '' }),
        error: (error: unknown) => {
          this.posting.set(null);
          this.fail('posting', error);
        },
      }),
    );
  }

  private fail(part: CardPart, error: unknown): void {
    this.errors.update((errors) => ({ ...errors, [part]: messageOf(error) }));
  }
}
