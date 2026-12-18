import { NgTemplateOutlet } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { forkJoin, from, Observable, of } from 'rxjs';
import { catchError, concatMap, map, switchMap, toArray } from 'rxjs/operators';

import { Education, EducationApi } from '../../core/api/education-api';
import { KnowledgeApi, KnowledgeEntry } from '../../core/api/knowledge-api';
import { Experience, Profile, ProfileApi } from '../../core/api/profile-api';
import { Project, ProjectApi } from '../../core/api/project-api';
import { ResumeApi, ResumeImport } from '../../core/api/resume-api';
import { SkillItem, SkillsApi } from '../../core/api/skills-api';
import { AuthApi } from '../../core/auth/auth-api';
import { Session, fieldErrorsOf, messageOf } from '../../core/auth/session';
import { dateRange, lines } from '../../shared/format/dates';
import { noteLike } from '../../shared/format/keywords';
import { ResumeDrop, ResumeFile } from '../../shared/resume-drop/resume-drop';
import { isDateLine, jobDates, readDates } from './record-dates';

type Kind = 'job' | 'project' | 'school' | 'letter';

interface Selection {
  kind: Kind;
  id: string;
}

interface ProjectBlock {
  id: string;
  name: string;
  summary: string;
  bullets: string[];
}

/** Lines the person wrote or kept that can be worded again for one job. */
const LINE_SOURCES = ['accomplishment', 'interview', 'resume', 'documentation'];

const LINE_LABELS: Record<string, string> = {
  interview: 'Interview answer',
  resume: 'From a file',
  documentation: 'Note',
  certification: 'Certification',
  award: 'Award',
};

type Pane = 'list' | 'side';

const PANES_KEY = 'vettyou.record.panes';

const LIST_WIDTH = { min: 200, max: 480, initial: 272 };

const SIDE_WIDTH = { min: 260, max: 560, initial: 352 };

/** Layout preference only. Nothing about the person's record or session is kept here. */
function storedWidth(pane: Pane, bounds: { min: number; max: number; initial: number }): number {
  try {
    const saved = JSON.parse(localStorage.getItem(PANES_KEY) ?? '{}') as Record<string, unknown>;
    const value = saved[pane];
    if (typeof value === 'number' && value >= bounds.min && value <= bounds.max) {
      return value;
    }
  } catch {
    // Fall through to the default size.
  }
  return bounds.initial;
}

const DATES_HELP = 'Write the dates like May 2025 – Present or 2024 – 2026.';

@Component({
  selector: 'app-resume-page',
  imports: [NgTemplateOutlet, RouterLink, ReactiveFormsModule, ResumeDrop],
  templateUrl: './resume-page.html',
  styleUrl: './resume-page.scss',
})
export class ResumePage {
  private readonly profiles = inject(ProfileApi);

  private readonly educationApi = inject(EducationApi);

  private readonly projectApi = inject(ProjectApi);

  private readonly skillsApi = inject(SkillsApi);

  private readonly knowledge = inject(KnowledgeApi);

  private readonly resumes = inject(ResumeApi);

  private readonly session = inject(Session);

  private readonly auth = inject(AuthApi);

  readonly datesHelp = DATES_HELP;

  readonly loading = signal(true);

  readonly missing = signal(false);

  readonly loadError = signal('');

  /** True after the record has loaded for this signed-in account. */
  readonly libraryReady = signal(false);

  readonly importing = signal(false);

  readonly importError = signal('');

  readonly pasting = signal(false);

  readonly result = signal<ImportOutcome | null>(null);

  readonly profile = signal<Profile | null>(null);

  readonly jobs = signal<Experience[]>([]);

  readonly projects = signal<ProjectBlock[]>([]);

  readonly schools = signal<Education[]>([]);

  readonly skillItems = signal<SkillItem[]>([]);

  readonly entries = signal<KnowledgeEntry[]>([]);

  readonly selected = signal<Selection | null>(null);

  readonly editing = signal(false);

  readonly saving = signal(false);

  readonly saveError = signal('');

  readonly sideError = signal('');

  readonly editingLine = signal<string | null>(null);

  readonly paste = new FormControl('', { nonNullable: true, validators: [Validators.required] });

  readonly skillDraft = new FormControl('', { nonNullable: true });

  readonly lineDraft = new FormControl('', { nonNullable: true });

  readonly summaryDraft = new FormControl('', { nonNullable: true });

  readonly awardDraft = new FormControl('', { nonNullable: true });

  readonly awardKind = new FormControl<'award' | 'certification'>('award', { nonNullable: true });

  readonly lineEdit = new FormControl('', { nonNullable: true, validators: [Validators.required] });

  readonly jobForm = new FormGroup({
    title: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    employer: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    location: new FormControl('', { nonNullable: true }),
    dates: new FormControl('', { nonNullable: true }),
    body: new FormControl('', { nonNullable: true }),
  });

  readonly schoolForm = new FormGroup({
    institution: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    credential: new FormControl('', { nonNullable: true }),
    fieldOfStudy: new FormControl('', { nonNullable: true }),
    dates: new FormControl('', { nonNullable: true }),
  });

  readonly job = computed(() => this.pick('job', this.jobs()));

  readonly project = computed(() => this.pick('project', this.projects()));

  readonly school = computed(() => this.pick('school', this.schools()));

  readonly letter = computed(() => this.pick('letter', this.typed('cover_letter')));

  readonly titles = computed(() => {
    const seen = new Set<string>();
    return this.jobs().filter((job) => {
      const key = job.title.trim().toLowerCase();
      if (key === '' || seen.has(key)) {
        return false;
      }
      seen.add(key);
      return true;
    });
  });

  readonly skillNames = computed(() => {
    const kept = this.skillItems()
      .filter((skill) => skill.status !== 'rejected')
      .map((skill) => skill.name);
    const written = this.typed('skill').map((line) => line.originalText);
    const seen = new Set<string>();
    const names: string[] = [];
    for (const raw of [...written, ...kept]) {
      const name = raw.trim();
      const key = name.toLowerCase();
      if (key !== '' && !seen.has(key)) {
        seen.add(key);
        names.push(name);
      }
    }
    return names;
  });

  readonly summaries = computed(() => this.typed('summary'));

  readonly writtenLines = computed(() =>
    this.entries().filter((line) => LINE_SOURCES.includes(line.sourceType) && line.status !== 'rejected'),
  );

  readonly awards = computed(() => [...this.typed('award'), ...this.typed('certification')]);

  readonly letters = computed(() => this.typed('cover_letter'));

  readonly facts = computed(() => {
    const profile = this.profile();
    if (!profile) {
      return [];
    }
    return [profile.location, profile.email, profile.phone, profile.website, profile.linkedin].filter(
      (part) => part.trim() !== '',
    );
  });

  /** Pane widths in pixels. The person can drag the dividers; the sizes are remembered on this device. */
  readonly listWidth = signal(storedWidth('list', LIST_WIDTH));

  readonly sideWidth = signal(storedWidth('side', SIDE_WIDTH));

  constructor() {
    this.load();
  }

  startResize(event: PointerEvent, pane: Pane): void {
    event.preventDefault();
    const handle = event.currentTarget as HTMLElement;
    handle.setPointerCapture?.(event.pointerId);
    const startX = event.clientX;
    const start = pane === 'list' ? this.listWidth() : this.sideWidth();
    const move = (next: PointerEvent): void => {
      const delta = next.clientX - startX;
      this.setWidth(pane, pane === 'list' ? start + delta : start - delta);
    };
    const stop = (): void => {
      handle.removeEventListener('pointermove', move);
      handle.removeEventListener('pointerup', stop);
      handle.removeEventListener('pointercancel', stop);
      this.saveWidths();
    };
    handle.addEventListener('pointermove', move);
    handle.addEventListener('pointerup', stop);
    handle.addEventListener('pointercancel', stop);
  }

  resizeByKey(event: KeyboardEvent, pane: Pane): void {
    const step = event.shiftKey ? 48 : 16;
    const direction = event.key === 'ArrowRight' ? 1 : event.key === 'ArrowLeft' ? -1 : 0;
    if (direction === 0) {
      return;
    }
    event.preventDefault();
    const current = pane === 'list' ? this.listWidth() : this.sideWidth();
    this.setWidth(pane, current + (pane === 'list' ? direction : -direction) * step);
    this.saveWidths();
  }

  resetWidths(): void {
    this.listWidth.set(LIST_WIDTH.initial);
    this.sideWidth.set(SIDE_WIDTH.initial);
    this.saveWidths();
  }

  private setWidth(pane: Pane, width: number): void {
    const bounds = pane === 'list' ? LIST_WIDTH : SIDE_WIDTH;
    const clamped = Math.round(Math.min(bounds.max, Math.max(bounds.min, width)));
    (pane === 'list' ? this.listWidth : this.sideWidth).set(clamped);
  }

  private saveWidths(): void {
    try {
      localStorage.setItem(PANES_KEY, JSON.stringify({ list: this.listWidth(), side: this.sideWidth() }));
    } catch {
      // Storage can be blocked; the sizes then last until the page closes.
    }
  }

  when(job: Experience): string {
    return jobDates(job, job.body);
  }

  schoolWhen(school: Education): string {
    return dateRange(school.startDate, school.endDate);
  }

  bullets(job: Experience): string[] {
    return lines(job.body).filter((line) => !isDateLine(line) && !noteLike(line));
  }

  notes(job: Experience): string[] {
    return lines(job.body).filter((line) => !isDateLine(line) && noteLike(line));
  }

  labelOf(line: KnowledgeEntry): string {
    return LINE_LABELS[line.sourceType] ?? '';
  }

  isSelected(kind: Kind, id: string): boolean {
    const current = this.selected();
    return current?.kind === kind && current.id === id;
  }

  select(kind: Kind, id: string): void {
    this.selected.set({ kind, id });
    this.editing.set(false);
    this.saveError.set('');
  }

  edit(): void {
    const job = this.job();
    const school = this.school();
    this.saveError.set('');
    if (job) {
      this.jobForm.reset({
        title: job.title,
        employer: job.employer,
        location: job.location,
        dates: this.when(job),
        body: job.body
          .split('\n')
          .filter((line) => !isDateLine(line))
          .join('\n')
          .trim(),
      });
    } else if (school) {
      this.schoolForm.reset({
        institution: school.institution,
        credential: school.credential,
        fieldOfStudy: school.fieldOfStudy,
        dates: this.schoolWhen(school),
      });
    } else {
      return;
    }
    this.editing.set(true);
  }

  cancelEdit(): void {
    this.editing.set(false);
    this.saveError.set('');
  }

  saveJob(): void {
    const job = this.job();
    this.jobForm.markAllAsTouched();
    if (!job || this.jobForm.invalid) {
      return;
    }
    const raw = this.jobForm.getRawValue();
    const dates = readDates(raw.dates);
    if (!dates) {
      this.jobForm.controls.dates.setErrors({ dates: true });
      return;
    }
    const kept = raw.body
      .split('\n')
      .map((line) => line.trimEnd())
      .filter((line) => line.trim() !== '');
    const body = (dates.line ? [...kept, dates.line] : kept).join('\n');
    this.saving.set(true);
    this.saveError.set('');
    this.profiles
      .saveExperience(job.id, {
        title: raw.title.trim(),
        employer: raw.employer.trim(),
        location: raw.location.trim(),
        startDate: dates.startDate,
        endDate: dates.current ? null : dates.endDate,
        current: dates.current,
        body,
      })
      .subscribe({
        next: (saved) => {
          this.saving.set(false);
          this.editing.set(false);
          this.jobs.update((list) => list.map((item) => (item.id === saved.id ? saved : item)));
        },
        error: (error: unknown) => this.failed(error),
      });
  }

  saveSchool(): void {
    const school = this.school();
    this.schoolForm.markAllAsTouched();
    if (!school || this.schoolForm.invalid) {
      return;
    }
    const raw = this.schoolForm.getRawValue();
    const dates = readDates(raw.dates);
    if (!dates || dates.line !== '') {
      this.schoolForm.controls.dates.setErrors({ dates: true });
      return;
    }
    this.saving.set(true);
    this.saveError.set('');
    this.educationApi
      .save(school.id, {
        institution: raw.institution.trim(),
        credential: raw.credential.trim(),
        fieldOfStudy: raw.fieldOfStudy.trim(),
        startDate: dates.startDate,
        endDate: dates.endDate,
      })
      .subscribe({
        next: (saved) => {
          this.saving.set(false);
          this.editing.set(false);
          this.schools.update((list) => list.map((item) => (item.id === saved.id ? saved : item)));
        },
        error: (error: unknown) => this.failed(error),
      });
  }

  removeSelected(): void {
    const current = this.selected();
    if (!current) {
      return;
    }
    const calls: Record<Kind, () => Observable<void>> = {
      job: () => this.profiles.deleteExperience(current.id),
      project: () => this.projectApi.remove(current.id),
      school: () => this.educationApi.remove(current.id),
      letter: () => this.knowledge.remove(current.id),
    };
    calls[current.kind]().subscribe({
      next: () => {
        this.selected.set(null);
        this.editing.set(false);
        this.load();
      },
      error: (error: unknown) => this.saveError.set(messageOf(error)),
    });
  }

  editLine(line: KnowledgeEntry): void {
    this.sideError.set('');
    this.lineEdit.setValue(line.originalText);
    this.editingLine.set(line.id);
  }

  cancelLine(): void {
    this.editingLine.set(null);
    this.sideError.set('');
  }

  saveLine(line: KnowledgeEntry): void {
    const text = this.lineEdit.value.trim();
    if (text === '') {
      this.sideError.set('Write the line, or remove it.');
      return;
    }
    this.knowledge
      .save(line.id, {
        sourceType: line.sourceType,
        employer: line.employer,
        title: line.title,
        startDate: line.startDate,
        endDate: line.endDate,
        originalText: text,
        technologies: line.technologies,
        setting: line.setting,
      })
      .subscribe({
        next: (saved) => {
          this.editingLine.set(null);
          this.sideError.set('');
          this.entries.update((list) => list.map((item) => (item.id === saved.id ? saved : item)));
        },
        error: (error: unknown) => this.sideFailed(error),
      });
  }

  removeLine(id: string): void {
    this.knowledge.remove(id).subscribe({
      next: () => this.entries.update((list) => list.filter((item) => item.id !== id)),
      error: (error: unknown) => this.sideFailed(error),
    });
  }

  addSkills(): void {
    const known = new Set(this.skillNames().map((name) => name.toLowerCase()));
    const words = this.skillDraft.value
      .split(/[,;\n]+/)
      .map((word) => word.trim())
      .filter((word, index, all) => word !== '' && !known.has(word.toLowerCase()) && all.indexOf(word) === index);
    if (words.length === 0) {
      this.skillDraft.setValue('');
      return;
    }
    forkJoin(words.map((word) => this.write('skill', word, word))).subscribe({
      next: (saved) => {
        this.skillDraft.setValue('');
        this.sideError.set('');
        this.entries.update((list) => [...saved, ...list]);
      },
      error: (error: unknown) => this.sideFailed(error),
    });
  }

  dropSkill(name: string): void {
    const key = name.trim().toLowerCase();
    const written = this.typed('skill').filter((line) => line.originalText.trim().toLowerCase() === key);
    const item = this.skillItems().find((skill) => skill.name.trim().toLowerCase() === key);
    const fromProjects = item?.uses.some((use) => use.kind === 'project') ?? false;
    if (item && !fromProjects && written.length === 0) {
      this.sideError.set(`${name} comes from the text of a job. Edit that job to change it.`);
      return;
    }
    this.sideError.set('');
    for (const line of written) {
      this.removeLine(line.id);
    }
    if (fromProjects) {
      this.skillsApi.decide(name, 'rejected').subscribe({
        next: (items) => this.skillItems.set(items),
        error: (error: unknown) => this.sideFailed(error),
      });
    }
  }

  addSentence(): void {
    this.addEntry(this.lineDraft, 'accomplishment');
  }

  addSummary(): void {
    this.addEntry(this.summaryDraft, 'summary');
  }

  addAward(): void {
    this.addEntry(this.awardDraft, this.awardKind.value);
  }

  importFiles(files: ResumeFile[]): void {
    if (files.length === 0) {
      return;
    }
    this.importError.set('');
    this.result.set(null);
    this.importing.set(true);
    from(files)
      .pipe(
        concatMap((file) =>
          this.resumes.importResume(file.fileName, file.body, file.encoding).pipe(
            map((imported) => ({ imported, error: '' })),
            catchError((error: unknown) => {
              const fieldErrors = fieldErrorsOf(error);
              const message = fieldErrors.length > 0 ? fieldErrors[0].message : messageOf(error);
              return of({ imported: null, error: `${file.fileName}: ${message}` });
            }),
          ),
        ),
        toArray(),
      )
      .subscribe((rows) => {
        this.importing.set(false);
        this.pasting.set(false);
        const errors = rows.flatMap((row) => (row.error ? [row.error] : []));
        const saved = rows.flatMap((row) => (row.imported ? [row.imported] : []));
        this.importError.set(errors.join(' '));
        this.result.set(saved.length > 0 ? outcome(saved) : null);
        if (saved.length > 0) {
          this.load();
        }
      });
  }

  pasteResume(): void {
    this.paste.markAsTouched();
    if (this.paste.invalid) {
      return;
    }
    this.importFiles([{ fileName: 'pasted-resume.txt', body: this.paste.value, encoding: 'text' }]);
  }

  private addEntry(control: FormControl<string>, sourceType: string): void {
    const text = control.value.trim();
    if (text.split(/\s+/).length < 2) {
      this.sideError.set('Write it as a short sentence or phrase.');
      return;
    }
    this.write(sourceType, '', text).subscribe({
      next: (saved) => {
        control.setValue('');
        this.sideError.set('');
        this.entries.update((list) => [saved, ...list]);
      },
      error: (error: unknown) => this.sideFailed(error),
    });
  }

  private write(sourceType: string, title: string, text: string): Observable<KnowledgeEntry> {
    return this.knowledge.create({
      sourceType,
      employer: '',
      title,
      startDate: null,
      endDate: null,
      originalText: text,
      technologies: '',
      setting: 'professional',
    });
  }

  private typed(sourceType: string): KnowledgeEntry[] {
    return this.entries().filter((line) => line.sourceType === sourceType && line.status !== 'rejected');
  }

  private pick<T extends { id: string }>(kind: Kind, list: T[]): T | undefined {
    const current = this.selected();
    return current?.kind === kind ? list.find((item) => item.id === current.id) : undefined;
  }

  private failed(error: unknown): void {
    this.saving.set(false);
    const fieldErrors = fieldErrorsOf(error);
    this.saveError.set(fieldErrors.length > 0 ? fieldErrors[0].message : messageOf(error));
  }

  private sideFailed(error: unknown): void {
    const fieldErrors = fieldErrorsOf(error);
    this.sideError.set(fieldErrors.length > 0 ? fieldErrors[0].message : messageOf(error));
  }

  private load(): void {
    this.loadError.set('');
    this.profiles
      .get()
      .pipe(
        switchMap((profile) => {
          this.profile.set(profile);
          return forkJoin({
            summaries: this.profiles.experiences(),
            schools: this.educationApi.list(),
            projects: this.projectApi.list(),
            skills: this.skillsApi.list(),
            entries: this.knowledge.list(),
          });
        }),
        switchMap((library) =>
          forkJoin({
            jobs:
              library.summaries.length === 0
                ? of([] as Experience[])
                : forkJoin(library.summaries.map((item) => this.profiles.experience(item.id))),
            projects:
              library.projects.length === 0
                ? of([] as Project[])
                : forkJoin(library.projects.map((item) => this.projectApi.get(item.id))),
            schools: of(library.schools),
            skills: of(library.skills),
            entries: of(library.entries),
          }),
        ),
      )
      .subscribe({
        next: (library) => {
          this.jobs.set(library.jobs);
          this.schools.set(library.schools);
          this.skillItems.set(library.skills);
          this.entries.set(library.entries);
          this.projects.set(library.projects.map(block));
          this.keepSelection();
          this.libraryReady.set(true);
          this.loading.set(false);
        },
        error: (error: unknown) => {
          if (error instanceof HttpErrorResponse && error.status === 401) {
            this.auth.me().subscribe({
              next: (account) => {
                this.session.adopt(account);
                this.loadError.set('Your record did not load. Refresh the page and try again.');
                this.loading.set(false);
              },
              error: () => {
                this.session.clear();
                this.missing.set(true);
                this.loading.set(false);
              },
            });
            return;
          }
          this.loading.set(false);
          this.loadError.set(messageOf(error));
        },
      });
  }

  private keepSelection(): void {
    if (this.job() || this.project() || this.school() || this.letter()) {
      return;
    }
    const first: Selection | null = this.jobs()[0]
      ? { kind: 'job', id: this.jobs()[0].id }
      : this.projects()[0]
        ? { kind: 'project', id: this.projects()[0].id }
        : this.schools()[0]
          ? { kind: 'school', id: this.schools()[0].id }
          : null;
    this.selected.set(first);
    this.editing.set(false);
  }
}

function block(project: Project): ProjectBlock {
  return {
    id: project.id,
    name: project.name,
    summary: project.summary,
    bullets: project.claims
      .filter((claim) => claim.kind === 'feature' && claim.status !== 'rejected')
      .map((claim) => claim.quote.replace(/^(?:[-*+]|\d+[.)])\s+/, '').trim() || claim.name),
  };
}

interface ImportOutcome {
  summary: string;
  jobs: ResumeImport['jobs'];
  projects: ResumeImport['projects'];
  schools: ResumeImport['schools'];
  skipped: string[];
}

function outcome(saved: ResumeImport[]): ImportOutcome {
  return {
    summary: tally(saved.map((item) => item.kind ?? 'resume')),
    jobs: saved.flatMap((item) => item.jobs),
    projects: saved.flatMap((item) => item.projects),
    schools: saved.flatMap((item) => item.schools),
    skipped: saved.flatMap((item) => item.skipped),
  };
}

function tally(kinds: string[]): string {
  const resumes = kinds.filter((kind) => kind === 'resume').length;
  const notes = kinds.filter((kind) => kind === 'readme').length;
  const letters = kinds.filter((kind) => kind === 'cover_letter').length;
  const parts = [
    resumes === 0 ? '' : `${resumes} ${resumes === 1 ? 'document' : 'documents'}`,
    notes === 0 ? '' : `${notes} ${notes === 1 ? 'project write-up' : 'project write-ups'}`,
    letters === 0 ? '' : `${letters} ${letters === 1 ? 'cover letter' : 'cover letters'}`,
  ].filter((part) => part !== '');
  return parts.length === 0 ? 'Stored.' : `Stored ${parts.join(', ')}.`;
}
