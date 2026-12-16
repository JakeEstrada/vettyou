import { NgTemplateOutlet } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, FormRecord, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { forkJoin, from, merge, of } from 'rxjs';
import { catchError, concatMap, map, switchMap, toArray } from 'rxjs/operators';

import { Education, EducationApi, EducationInput } from '../../core/api/education-api';
import { JobPostingApi, JobPostingSummary } from '../../core/api/job-posting-api';
import { KnowledgeApi, KnowledgeEntry } from '../../core/api/knowledge-api';
import { ProfileApi } from '../../core/api/profile-api';
import { Project, ProjectApi, ProjectDetails } from '../../core/api/project-api';
import { ResumeApi, ResumeImport } from '../../core/api/resume-api';
import { SkillItem, SkillsApi } from '../../core/api/skills-api';
import { TailoredResume, TailoredResumeApi, TailoredResumeSummary } from '../../core/api/tailored-resume-api';
import { AuthApi } from '../../core/auth/auth-api';
import { Session, fieldErrorsOf, messageOf } from '../../core/auth/session';
import { dateRange, lines } from '../../shared/format/dates';
import { noteLike } from '../../shared/format/keywords';
import { ResumeDrop, ResumeFile } from '../../shared/resume-drop/resume-drop';
import { EMPTY_SHEET, SheetJob, SheetModel, sheetFromDocument } from './resume-sheet';

interface DraftJob {
  id: string;
  employer: string;
  title: string;
  location: string;
  startDate: string | null;
  endDate: string | null;
  current: boolean;
}

interface ProjectBlock {
  id: string;
  name: string;
  bullets: string[];
  details: ProjectDetails;
}

interface JobFields {
  employer: FormControl<string>;
  title: FormControl<string>;
  location: FormControl<string>;
  startDate: FormControl<string>;
  endDate: FormControl<string>;
  current: FormControl<boolean>;
  body: FormControl<string>;
}

interface SchoolFields {
  institution: FormControl<string>;
  credential: FormControl<string>;
  fieldOfStudy: FormControl<string>;
  startDate: FormControl<string>;
  endDate: FormControl<string>;
}

interface LineFields {
  originalText: FormControl<string>;
  startDate: FormControl<string>;
  endDate: FormControl<string>;
}

const LINE_GROUPS: [string, string][] = [
  ['skill', 'Skills you wrote down'],
  ['accomplishment', 'Accomplishments'],
  ['certification', 'Certifications'],
  ['award', 'Awards'],
  ['cover_letter', 'Cover letters'],
  ['documentation', 'Notes'],
  ['github_readme', 'Write-ups'],
  ['interview', 'Interview answers'],
];

export interface RecentItem {
  postingId: string;
  resumeId: string;
  title: string;
  company: string;
  version: number;
  createdAt: string;
  total: number | null;
}

const CATEGORIES: Record<string, string> = {
  language: 'Languages',
  framework: 'Frameworks',
  database: 'Databases',
  platform: 'Cloud and platforms',
  practice: 'Practices',
  tool: 'Tools',
};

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

  private readonly postings = inject(JobPostingApi);

  private readonly tailored = inject(TailoredResumeApi);

  private readonly resumes = inject(ResumeApi);

  private readonly route = inject(ActivatedRoute);

  private readonly router = inject(Router);

  private readonly session = inject(Session);

  private readonly auth = inject(AuthApi);

  readonly loading = signal(true);

  readonly missing = signal(false);

  readonly loadError = signal('');

  /** True after the resume library has loaded for this signed-in account. */
  readonly libraryReady = signal(false);

  readonly importing = signal(false);

  readonly importError = signal('');

  readonly pasting = signal(false);

  readonly result = signal<ImportOutcome | null>(null);

  readonly view = signal<'master' | 'recent'>('master');

  readonly jobs = signal<DraftJob[]>([]);

  readonly schools = signal<Education[]>([]);

  readonly projectBlocks = signal<ProjectBlock[]>([]);

  readonly skillItems = signal<SkillItem[]>([]);

  readonly lines = signal<KnowledgeEntry[]>([]);

  readonly recents = signal<RecentItem[]>([]);

  readonly opened = signal<TailoredResume | null>(null);

  readonly opening = signal(false);

  readonly saving = signal(false);

  readonly saveError = signal('');

  readonly savedNote = signal('');

  private readonly savedContact = signal('');

  private readonly savedJobs = signal('');

  private readonly savedSchools = signal('');

  private readonly savedProjects = signal('');

  private readonly savedLines = signal('');

  private readonly tick = signal(0);

  private readonly recentMeta = signal<SheetModel>(EMPTY_SHEET);

  private wantedPosting = '';

  private wantedResume = '';

  readonly contact = new FormGroup({
    displayName: new FormControl('', { nonNullable: true }),
    email: new FormControl('', { nonNullable: true }),
    phone: new FormControl('', { nonNullable: true }),
    location: new FormControl('', { nonNullable: true }),
    website: new FormControl('', { nonNullable: true }),
    linkedin: new FormControl('', { nonNullable: true }),
  });

  readonly jobForms = new FormRecord<FormGroup<JobFields>>({});

  readonly schoolForms = new FormRecord<FormGroup<SchoolFields>>({});

  readonly projectForms = new FormRecord<FormGroup<{ summary: FormControl<string> }>>({});

  readonly lineForms = new FormRecord<FormGroup<LineFields>>({});

  readonly added = new FormGroup({
    sourceType: new FormControl('accomplishment', { nonNullable: true }),
    originalText: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    startDate: new FormControl('', { nonNullable: true }),
    endDate: new FormControl('', { nonNullable: true }),
  });

  readonly recentForm = new FormRecord<FormControl<string>>({});

  readonly paste = new FormControl('', { nonNullable: true, validators: [Validators.required] });

  readonly dirty = computed(() => {
    this.tick();
    return (
      this.contactKey() !== this.savedContact() ||
      this.jobSnapshot() !== this.savedJobs() ||
      this.schoolSnapshot() !== this.savedSchools() ||
      this.projectSnapshot() !== this.savedProjects() ||
      this.lineSnapshot() !== this.savedLines()
    );
  });

  readonly shown = computed(() => {
    this.tick();
    return this.view() === 'recent' ? this.recentPreview() : this.masterSheet();
  });

  constructor() {
    merge(
      this.contact.valueChanges,
      this.jobForms.valueChanges,
      this.schoolForms.valueChanges,
      this.projectForms.valueChanges,
      this.lineForms.valueChanges,
      this.recentForm.valueChanges,
    )
      .pipe(takeUntilDestroyed())
      .subscribe(() => {
      this.tick.update((n) => n + 1);
      this.savedNote.set('');
    });
    this.route.queryParamMap.pipe(takeUntilDestroyed()).subscribe((params) => {
      const view = params.get('view');
      if (view === 'recent' || view === 'master') {
        this.view.set(view);
      }
      this.wantedPosting = params.get('posting') ?? '';
      this.wantedResume = params.get('resume') ?? '';
    });
    this.load();
  }

  setView(view: 'master' | 'recent'): void {
    this.view.set(view);
    void this.router.navigate([], { queryParams: { view }, queryParamsHandling: 'merge', replaceUrl: true });
    if (view === 'recent') {
      this.openDefaultRecent();
    }
  }

  bodyControl(id: string): FormControl<string> {
    return this.jobForms.controls[id].controls.body;
  }

  readonly skillDraft = new FormControl('', { nonNullable: true });

  readonly lineDraft = new FormControl('', { nonNullable: true });

  keptSkills(): SkillItem[] {
    return this.skillItems().filter((skill) => skill.status !== 'rejected');
  }

  skillNames(): string[] {
    const written = this.lines()
      .filter((line) => line.sourceType === 'skill' && line.status !== 'rejected')
      .map((line) => line.originalText.trim());
    const seen = new Set<string>();
    const names: string[] = [];
    for (const name of [...this.keptSkills().map((skill) => skill.name), ...written]) {
      const key = name.trim().toLowerCase();
      if (key === '' || seen.has(key)) {
        continue;
      }
      seen.add(key);
      names.push(name.trim());
    }
    return names;
  }

  entries(sourceType: string): KnowledgeEntry[] {
    return this.lines().filter((line) => line.sourceType === sourceType && line.status !== 'rejected');
  }

  jobLines(id: string): string[] {
    this.tick();
    const body = this.jobForms.controls[id]?.controls.body.value ?? '';
    return body === '' ? [''] : body.split('\n');
  }

  setJobLine(id: string, index: number, value: string): void {
    const next = this.jobLines(id);
    next[index] = value;
    const control = this.bodyControl(id);
    control.setValue(next.join('\n'));
    control.markAsDirty();
  }

  addSkills(): void {
    const words = this.skillDraft.value
      .split(/[,;\n]+/)
      .map((word) => word.trim())
      .filter((word) => word !== '');
    if (words.length === 0) {
      return;
    }
    forkJoin(
      words.map((word) =>
        this.knowledge.create({
          sourceType: 'skill',
          employer: '',
          title: word,
          startDate: null,
          endDate: null,
          originalText: word,
          technologies: '',
          setting: 'professional',
        }),
      ),
    ).subscribe({
      next: () => {
        this.skillDraft.setValue('');
        this.load();
      },
      error: (error: unknown) => this.saveError.set(messageOf(error)),
    });
  }

  addSentence(): void {
    const text = this.lineDraft.value.trim();
    if (text.split(/\s+/).length < 2) {
      this.saveError.set('Write the line as a short sentence.');
      return;
    }
    this.knowledge
      .create({
        sourceType: 'accomplishment',
        employer: '',
        title: '',
        startDate: null,
        endDate: null,
        originalText: text,
        technologies: '',
        setting: 'professional',
      })
      .subscribe({
        next: () => {
          this.lineDraft.setValue('');
          this.saveError.set('');
          this.load();
        },
        error: (error: unknown) => this.saveError.set(messageOf(error)),
      });
  }

  dropSkill(name: string): void {
    const key = name.trim().toLowerCase();
    if (this.keptSkills().some((skill) => skill.name.trim().toLowerCase() === key)) {
      this.removeSkill(name);
    }
    for (const line of this.lines()) {
      if (line.sourceType === 'skill' && line.originalText.trim().toLowerCase() === key) {
        this.removeLine(line.id);
      }
    }
  }

  aboutFacts(): { label: string; value: string }[] {
    const contact = this.contact.getRawValue();
    return [
      ['Name', contact.displayName],
      ['Email', contact.email],
      ['Phone', contact.phone],
      ['Location', contact.location],
      ['Website', contact.website],
      ['Link', contact.linkedin],
    ]
      .filter(([, value]) => value.trim() !== '')
      .map(([label, value]) => ({ label, value }));
  }

  hasStored(): boolean {
    return (
      this.aboutFacts().length > 0 ||
      this.jobs().length > 0 ||
      this.projectBlocks().length > 0 ||
      this.schools().length > 0 ||
      this.keptSkills().length > 0 ||
      this.lineGroups().length > 0
    );
  }

  lineGroups(): { id: string; label: string; items: KnowledgeEntry[] }[] {
    return LINE_GROUPS.map(([id, label]) => ({
      id,
      label,
      items: this.lines().filter((line) => line.sourceType === id && line.status !== 'rejected'),
    })).filter((group) => group.items.length > 0);
  }

  repeatsJob(id: string): boolean {
    this.tick();
    const key = this.jobLabel(id);
    if (key === '|') {
      return false;
    }
    return this.jobs().filter((job) => this.jobLabel(job.id) === key).length > 1;
  }

  repeatsLine(id: string): boolean {
    this.tick();
    const key = (this.lineForms.controls[id]?.controls.originalText.value ?? '').trim().toLowerCase();
    if (key.length < 12) {
      return false;
    }
    return this.lines().filter((line) => (this.lineForms.controls[line.id]?.controls.originalText.value ?? '').trim().toLowerCase() === key).length > 1;
  }

  recentControl(key: string): FormControl<string> {
    return this.recentForm.controls[key];
  }

  openRecent(item: RecentItem): void {
    this.opening.set(true);
    this.tailored.get(item.postingId, item.resumeId).subscribe({
      next: (resume) => {
        this.opening.set(false);
        this.opened.set(resume);
        this.fillRecent(sheetFromDocument(resume.document));
      },
      error: (error: unknown) => {
        this.opening.set(false);
        this.loadError.set(messageOf(error));
      },
    });
  }

  save(): void {
    this.saveError.set('');
    this.savedNote.set('');
    const calls = [];
    if (this.contactKey() !== this.savedContact()) {
      calls.push(this.profiles.save(this.contact.getRawValue()));
    }
    const savedJobs = new Map(
      (JSON.parse(this.savedJobs() || '[]') as { id: string }[]).map((job) => [job.id, JSON.stringify(job)]),
    );
    for (const job of this.jobs()) {
      const raw = this.jobForms.controls[job.id]?.getRawValue();
      if (!raw || JSON.stringify({ id: job.id, ...raw }) === savedJobs.get(job.id)) {
        continue;
      }
      calls.push(
        this.profiles.saveExperience(job.id, {
          employer: raw.employer,
          title: raw.title,
          location: raw.location,
          startDate: raw.startDate || null,
          endDate: raw.current || raw.endDate === '' ? null : raw.endDate,
          current: raw.current,
          body: raw.body,
        }),
      );
    }
    const savedSchools = new Map(
      (JSON.parse(this.savedSchools() || '[]') as { id: string }[]).map((school) => [school.id, JSON.stringify(school)]),
    );
    for (const school of this.schools()) {
      const raw = this.schoolForms.controls[school.id]?.getRawValue();
      if (!raw || JSON.stringify({ id: school.id, ...raw }) === savedSchools.get(school.id)) {
        continue;
      }
      const body: EducationInput = {
        institution: raw.institution,
        credential: raw.credential,
        fieldOfStudy: raw.fieldOfStudy,
        startDate: raw.startDate || null,
        endDate: raw.endDate || null,
      };
      calls.push(this.educationApi.save(school.id, body));
    }
    const savedProjects = new Map(
      (JSON.parse(this.savedProjects() || '[]') as { id: string; summary: string }[]).map((project) => [
        project.id,
        project.summary,
      ]),
    );
    for (const project of this.projectBlocks()) {
      const summary = this.projectForms.controls[project.id]?.controls.summary.value ?? '';
      if (summary === (savedProjects.get(project.id) ?? '')) {
        continue;
      }
      calls.push(this.projectApi.save(project.id, { ...project.details, summary }));
    }
    const savedLines = new Map(
      (JSON.parse(this.savedLines() || '[]') as { id: string }[]).map((line) => [line.id, JSON.stringify(line)]),
    );
    for (const line of this.lines()) {
      const raw = this.lineForms.controls[line.id]?.getRawValue();
      if (!raw || line.status === 'rejected' || JSON.stringify({ id: line.id, ...raw }) === savedLines.get(line.id)) {
        continue;
      }
      calls.push(
        this.knowledge.save(line.id, {
          sourceType: line.sourceType,
          employer: line.employer,
          title: line.title,
          startDate: raw.startDate || null,
          endDate: raw.endDate || null,
          originalText: raw.originalText,
          technologies: line.technologies,
          setting: line.setting,
        }),
      );
    }
    if (calls.length === 0) {
      return;
    }
    this.saving.set(true);
    forkJoin(calls).subscribe({
      next: () => {
        this.saving.set(false);
        this.remember();
        this.savedNote.set('Saved. A resume for a job is built later, from this record.');
      },
      error: (error: unknown) => {
        this.saving.set(false);
        const fieldErrors = fieldErrorsOf(error);
        this.saveError.set(fieldErrors.length > 0 ? fieldErrors[0].message : messageOf(error));
      },
    });
  }

  importResume(file: ResumeFile): void {
    this.importFiles([file]);
  }

  importFiles(files: ResumeFile[]): void {
    if (files.length === 0) {
      return;
    }
    this.importError.set('');
    this.result.set(null);
    this.importing.set(true);
    this.view.set('master');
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

  private load(): void {
    this.loadError.set('');
    this.profiles
      .get()
      .pipe(
        switchMap((profile) => {
          this.contact.setValue(profile, { emitEvent: false });
          this.savedContact.set(this.contactKey());
          return forkJoin({
            summaries: this.profiles.experiences(),
            schools: this.educationApi.list(),
            projects: this.projectApi.list(),
            skills: this.skillsApi.list(),
            postings: this.postings.list(),
            lines: this.knowledge.list(),
          });
        }),
        switchMap((library) =>
          forkJoin({
            jobs:
              library.summaries.length === 0
                ? of([])
                : forkJoin(library.summaries.map((item) => this.profiles.experience(item.id))),
            projects:
              library.projects.length === 0
                ? of([] as Project[])
                : forkJoin(library.projects.map((item) => this.projectApi.get(item.id))),
            recents:
              library.postings.length === 0
                ? of([] as RecentItem[])
                : forkJoin(library.postings.map((posting) => this.recentOf(posting))),
            schools: of(library.schools),
            skills: of(library.skills),
            lines: of(library.lines),
          }),
        ),
      )
      .subscribe({
        next: (library) => {
          this.schools.set(library.schools);
          this.skillItems.set(library.skills);
          this.lines.set(library.lines);
          this.projectBlocks.set(
            library.projects.map((project) => ({
              id: project.id,
              name: project.name,
              bullets: project.claims
                .filter((claim) => claim.kind === 'feature' && claim.status !== 'rejected')
                .map((claim) => claim.quote.replace(/^(?:[-*+]|\d+[.)])\s+/, '').trim() || claim.name),
              details: {
                summary: project.summary,
                repoUrl: project.repoUrl,
                liveUrl: project.liveUrl,
                setting: project.setting,
              },
            })),
          );
          this.fillRecord(library.jobs, library.schools, library.projects, library.lines);
          const recents = library.recents
            .filter((item): item is RecentItem => item !== null)
            .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
          this.recents.set(recents);
          this.libraryReady.set(true);
          this.loading.set(false);
          if (this.view() === 'recent') {
            this.openDefaultRecent();
          }
        },
        error: (error: unknown) => {
          if (error instanceof HttpErrorResponse && error.status === 401) {
            this.auth.me().subscribe({
              next: (account) => {
                this.session.adopt(account);
                this.loadError.set('Your resume did not load. Refresh the page and try again.');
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

  private recentOf(posting: JobPostingSummary) {
    return this.tailored.list(posting.id).pipe(
      map((list: TailoredResumeSummary[]): RecentItem | null => {
        const latest = list[0];
        if (!latest) {
          return null;
        }
        return {
          postingId: posting.id,
          resumeId: latest.id,
          title: posting.title,
          company: posting.company,
          version: latest.version,
          createdAt: latest.createdAt,
          total: latest.total,
        };
      }),
      catchError(() => of(null)),
    );
  }

  private openDefaultRecent(): void {
    const items = this.recents();
    if (items.length === 0 || this.opened()) {
      return;
    }
    const wanted = items.find(
      (item) => item.postingId === this.wantedPosting && item.resumeId === this.wantedResume,
    );
    this.openRecent(wanted ?? items[0]);
  }

  private fillRecent(sheet: SheetModel): void {
    for (const name of Object.keys(this.recentForm.controls)) {
      this.recentForm.removeControl(name, { emitEvent: false });
    }
    sheet.jobs.forEach((job, jobIndex) => {
      job.bullets.forEach((bullet, bulletIndex) => {
        this.recentForm.addControl(`job-${jobIndex}-${bulletIndex}`, new FormControl(bullet, { nonNullable: true }), {
          emitEvent: false,
        });
      });
    });
    sheet.projects.forEach((project, projectIndex) => {
      project.bullets.forEach((bullet, bulletIndex) => {
        this.recentForm.addControl(
          `project-${projectIndex}-${bulletIndex}`,
          new FormControl(bullet, { nonNullable: true }),
          { emitEvent: false },
        );
      });
    });
    this.recentMeta.set(sheet);
    this.tick.update((n) => n + 1);
  }

  private masterSheet(): SheetModel {
    const contact = this.contact.getRawValue();
    const groups = new Map<string, string[]>();
    for (const skill of this.skillItems()) {
      if (skill.status !== 'kept') {
        continue;
      }
      const label = CATEGORIES[skill.category] ?? skill.category;
      groups.set(label, [...(groups.get(label) ?? []), skill.name]);
    }
    const current = this.jobs().find((job) => job.current);
    return {
      name: contact.displayName,
      tagline: (current ?? this.jobs()[0])?.title ?? '',
      contact: [contact.phone, contact.location, contact.email, contact.website, contact.linkedin].filter(
        (part) => part !== '',
      ),
      skills: [...groups].map(([label, names]) => ({ label, text: names.join(', ') })),
      jobs: this.jobs().map((job) => ({
        title: job.title,
        org: job.employer,
        subtitle: job.location,
        dates: dateRange(job.startDate, job.endDate, job.current),
        bullets: lines(this.jobForms.controls[job.id]?.controls.body.value ?? '').filter((line) => !noteLike(line)),
      })),
      projects: this.projectBlocks().map((project) => ({
        title: project.name,
        org: '',
        subtitle: '',
        dates: '',
        bullets: project.bullets,
      })),
      schools: this.schools().map((school) => ({
        title: [school.credential, school.fieldOfStudy].filter((part) => part !== '').join(' '),
        subtitle: school.institution,
        dates: dateRange(school.startDate, school.endDate),
      })),
    };
  }

  private recentPreview(): SheetModel {
    const sheet = this.recentMeta();
    const bullets = (kind: 'job' | 'project', entry: SheetJob, index: number): string[] =>
      entry.bullets.map((_, bulletIndex) => this.recentForm.controls[`${kind}-${index}-${bulletIndex}`]?.value ?? '');
    return {
      ...sheet,
      jobs: sheet.jobs.map((job, index) => ({ ...job, bullets: bullets('job', job, index) })),
      projects: sheet.projects.map((project, index) => ({
        ...project,
        bullets: bullets('project', project, index),
      })),
    };
  }

  private contactKey(): string {
    return JSON.stringify(this.contact.getRawValue());
  }

  removeJob(id: string): void {
    this.profiles.deleteExperience(id).subscribe({
      next: () => this.load(),
      error: (error: unknown) => this.saveError.set(messageOf(error)),
    });
  }

  removeProject(id: string): void {
    this.projectApi.remove(id).subscribe({
      next: () => this.load(),
      error: (error: unknown) => this.saveError.set(messageOf(error)),
    });
  }

  removeSchool(id: string): void {
    this.educationApi.remove(id).subscribe({
      next: () => this.load(),
      error: (error: unknown) => this.saveError.set(messageOf(error)),
    });
  }

  removeSkill(name: string): void {
    this.skillsApi.decide(name, 'rejected').subscribe({
      next: (items) => this.skillItems.set(items),
      error: (error: unknown) => this.saveError.set(messageOf(error)),
    });
  }

  removeLine(id: string): void {
    this.knowledge.remove(id).subscribe({
      next: () => this.load(),
      error: (error: unknown) => this.saveError.set(messageOf(error)),
    });
  }

  addLine(): void {
    this.added.markAllAsTouched();
    if (this.added.invalid) {
      return;
    }
    const raw = this.added.getRawValue();
    this.knowledge
      .create({
        sourceType: raw.sourceType,
        employer: '',
        title: '',
        startDate: raw.startDate || null,
        endDate: raw.endDate || null,
        originalText: raw.originalText,
        technologies: '',
        setting: 'professional',
      })
      .subscribe({
        next: () => {
          this.added.reset({ sourceType: 'accomplishment', originalText: '', startDate: '', endDate: '' });
          this.load();
        },
        error: (error: unknown) => {
          const fieldErrors = fieldErrorsOf(error);
          this.saveError.set(fieldErrors.length > 0 ? fieldErrors[0].message : messageOf(error));
        },
      });
  }

  private fillRecord(jobs: { id: string; employer: string; title: string; location: string; startDate: string | null; endDate: string | null; current: boolean; body: string }[], schools: Education[], projects: Project[], lines: KnowledgeEntry[]): void {
    this.clear(this.jobForms);
    this.clear(this.schoolForms);
    this.clear(this.projectForms);
    this.clear(this.lineForms);
    const drafts: DraftJob[] = jobs.map((job) => {
      this.jobForms.addControl(
        job.id,
        new FormGroup({
          employer: new FormControl(job.employer, { nonNullable: true, validators: [Validators.required] }),
          title: new FormControl(job.title, { nonNullable: true, validators: [Validators.required] }),
          location: new FormControl(job.location, { nonNullable: true }),
          startDate: new FormControl(job.startDate ?? '', { nonNullable: true }),
          endDate: new FormControl(job.endDate ?? '', { nonNullable: true }),
          current: new FormControl(job.current, { nonNullable: true }),
          body: new FormControl(job.body, { nonNullable: true, validators: [Validators.required] }),
        }),
        { emitEvent: false },
      );
      return {
        id: job.id,
        employer: job.employer,
        title: job.title,
        location: job.location,
        startDate: job.startDate,
        endDate: job.endDate,
        current: job.current,
      };
    });
    this.jobs.set(drafts);
    for (const school of schools) {
      this.schoolForms.addControl(
        school.id,
        new FormGroup({
          institution: new FormControl(school.institution, { nonNullable: true, validators: [Validators.required] }),
          credential: new FormControl(school.credential, { nonNullable: true }),
          fieldOfStudy: new FormControl(school.fieldOfStudy, { nonNullable: true }),
          startDate: new FormControl(school.startDate ?? '', { nonNullable: true }),
          endDate: new FormControl(school.endDate ?? '', { nonNullable: true }),
        }),
        { emitEvent: false },
      );
    }
    for (const project of projects) {
      this.projectForms.addControl(
        project.id,
        new FormGroup({
          summary: new FormControl(project.summary, { nonNullable: true }),
        }),
        { emitEvent: false },
      );
    }
    for (const line of lines) {
      this.lineForms.addControl(
        line.id,
        new FormGroup({
          originalText: new FormControl(line.originalText, { nonNullable: true, validators: [Validators.required] }),
          startDate: new FormControl(line.startDate ?? '', { nonNullable: true }),
          endDate: new FormControl(line.endDate ?? '', { nonNullable: true }),
        }),
        { emitEvent: false },
      );
    }
    this.remember();
  }

  private clear(record: FormRecord): void {
    for (const name of Object.keys(record.controls)) {
      record.removeControl(name, { emitEvent: false });
    }
  }

  private remember(): void {
    this.savedContact.set(this.contactKey());
    this.savedJobs.set(this.jobSnapshot());
    this.savedSchools.set(this.schoolSnapshot());
    this.savedProjects.set(this.projectSnapshot());
    this.savedLines.set(this.lineSnapshot());
    this.tick.update((n) => n + 1);
  }

  private jobLabel(id: string): string {
    const group = this.jobForms.controls[id];
    if (!group) {
      return '|';
    }
    return `${group.controls.employer.value}|${group.controls.title.value}`.trim().toLowerCase();
  }

  private jobSnapshot(): string {
    return JSON.stringify(
      this.jobs().map((job) => ({ id: job.id, ...this.jobForms.controls[job.id].getRawValue() })),
    );
  }

  private schoolSnapshot(): string {
    return JSON.stringify(
      this.schools().map((school) => ({ id: school.id, ...this.schoolForms.controls[school.id].getRawValue() })),
    );
  }

  private projectSnapshot(): string {
    return JSON.stringify(
      this.projectBlocks().map((project) => ({
        id: project.id,
        summary: this.projectForms.controls[project.id]?.controls.summary.value ?? '',
      })),
    );
  }

  private lineSnapshot(): string {
    return JSON.stringify(
      this.lines().map((line) => ({ id: line.id, ...this.lineForms.controls[line.id].getRawValue() })),
    );
  }
}

interface ImportOutcome {
  summary: string;
  profile: ResumeImport['profile'];
  jobs: ResumeImport['jobs'];
  projects: ResumeImport['projects'];
  schools: ResumeImport['schools'];
  skipped: string[];
  reviewLines: ResumeImport['reviewLines'];
}

function outcome(saved: ResumeImport[]): ImportOutcome {
  const kinds = saved.map((item) => item.kind ?? 'resume');
  const last = saved[saved.length - 1];
  return {
    summary: tally(kinds),
    profile: saved.find((item) => item.kind === 'resume')?.profile ?? last.profile,
    jobs: saved.flatMap((item) => item.jobs),
    projects: saved.flatMap((item) => item.projects),
    schools: saved.flatMap((item) => item.schools),
    skipped: saved.flatMap((item) => item.skipped),
    reviewLines: saved.flatMap((item) => item.reviewLines),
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
