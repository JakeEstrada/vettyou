import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { KnowledgeEntry } from '../../core/api/knowledge-api';
import { ResumePage } from './resume-page';

const PROFILE = {
  displayName: 'Avery Chen',
  email: 'avery@example.com',
  phone: '',
  location: 'Seattle, WA',
  website: '',
  linkedin: '',
};

const STORED = { profile: PROFILE, projects: [], schools: [], skipped: [], reviewLines: [] };

interface Library {
  jobs?: { id: string; employer: string; title: string; location: string; startDate: string | null; endDate: string | null; current: boolean; body: string }[];
  entries?: KnowledgeEntry[];
}

function flushLibrary(http: HttpTestingController, library: Library = {}): void {
  const jobs = library.jobs ?? [];
  http.expectOne('/api/v1/profile').flush(PROFILE);
  http.expectOne('/api/v1/experiences').flush(jobs.map(({ location, body, ...summary }) => summary));
  http.expectOne('/api/v1/educations').flush([]);
  http.expectOne('/api/v1/projects').flush([]);
  http.expectOne('/api/v1/skills').flush([]);
  http.expectOne('/api/v1/knowledge').flush(library.entries ?? []);
  for (const job of jobs) {
    http.expectOne(`/api/v1/experiences/${job.id}`).flush({ ...job, versions: [] });
  }
}

function entry(id: string, sourceType: string, originalText: string): KnowledgeEntry {
  return {
    id,
    sourceType,
    employer: '',
    title: '',
    startDate: null,
    endDate: null,
    originalText,
    technologies: '',
    setting: 'professional',
    normalizedText: originalText.toLowerCase(),
    status: 'approved',
    contentHash: id,
    createdAt: '2026-12-01T00:00:00Z',
    updatedAt: '2026-12-01T00:00:00Z',
  };
}

const WELDER = {
  id: 'j1',
  employer: 'Harbor Metal',
  title: 'Welder',
  location: 'Tacoma, WA',
  startDate: null,
  endDate: null,
  current: true,
  body: '- Fabricated structural steel for commercial buildings\n2024 - Present',
};

describe('ResumePage', () => {
  async function setup() {
    await TestBed.configureTestingModule({
      imports: [ResumePage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    const fixture = TestBed.createComponent(ResumePage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/me').flush({ id: 'avery', email: 'avery@example.com' });
    return { fixture, http };
  }

  async function render(library: Library = {}) {
    const { fixture, http } = await setup();
    flushLibrary(http, library);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, http, page: fixture.nativeElement as HTMLElement, component: fixture.componentInstance };
  }

  it('sends a pasted resume and reloads the record', async () => {
    const { fixture, http, component } = await render();

    component.paste.setValue('Avery Chen\n\nEXPERIENCE\n\nNurse\nCity Hospital\n');
    component.pasteResume();
    const request = http.expectOne('/api/v1/resumes/import');
    expect(request.request.body).toEqual({
      fileName: 'pasted-resume.txt',
      body: 'Avery Chen\n\nEXPERIENCE\n\nNurse\nCity Hospital\n',
      encoding: 'text',
    });
    request.flush({ ...STORED, jobs: [{ id: 'j1', label: 'Nurse at City Hospital' }] });
    flushLibrary(http);
    await fixture.whenStable();

    expect(component.result()?.jobs.map((job) => job.label)).toEqual(['Nurse at City Hospital']);
    http.verify();
  });

  it('sends every dropped file before it reloads the record', async () => {
    const { fixture, http, component } = await render();

    component.importFiles([
      { fileName: 'nurse-resume.txt', body: 'resume', encoding: 'text' },
      { fileName: 'README.md', body: '# Ward Notes', encoding: 'text' },
      { fileName: 'note.txt', body: 'Dear hiring team, I looked after patients.', encoding: 'text' },
    ]);
    http.expectOne('/api/v1/resumes/import').flush({ ...STORED, jobs: [], kind: 'resume' });
    http.expectOne('/api/v1/resumes/import').flush({ ...STORED, jobs: [], projects: [{ id: 'p1', label: 'Ward Notes' }], kind: 'readme' });
    http.expectOne('/api/v1/resumes/import').flush({ ...STORED, jobs: [], kind: 'cover_letter' });
    flushLibrary(http);
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).querySelector('.upload-master')?.textContent ?? '';
    expect(text).toContain('Stored 1 document, 1 project write-up, 1 cover letter.');
    http.verify();
  });

  it('shows every section for a new account with the upload in the header', async () => {
    const { page, http } = await render();

    expect(page.querySelector('.upload-master app-resume-drop')).not.toBeNull();
    for (const id of ['skills', 'titles', 'experience', 'projects', 'education', 'summaries', 'lines', 'awards']) {
      expect(page.querySelector(`#${id}-heading`)).not.toBeNull();
    }
    expect(page.querySelector('h1')?.textContent).toContain('Avery Chen');
    expect(page.textContent).toContain('Seattle, WA');
    expect(page.querySelector('input[type="date"]')).toBeNull();
    http.verify();
  });

  it('has one Choose files button and no second "Add files" control', async () => {
    const { page, http } = await render();

    const labels = Array.from(page.querySelectorAll('.upload-master label.pick')).map((label) => label.textContent?.trim());
    expect(labels).toEqual(['Choose files']);
    expect(page.querySelector('.upload-master')?.textContent).not.toContain('Add files');
    http.verify();
  });

  it('resizes the list and side panes by keyboard and by drag, within limits', async () => {
    const { fixture, page, http, component } = await render();

    const board = page.querySelector('.board') as HTMLElement;
    expect(board.style.getPropertyValue('--list-w')).toBe('272px');
    expect(page.querySelectorAll('.board [role="separator"]').length).toBe(2);

    component.resizeByKey(new KeyboardEvent('keydown', { key: 'ArrowRight', shiftKey: true }), 'list');
    expect(component.listWidth()).toBe(320);
    component.resizeByKey(new KeyboardEvent('keydown', { key: 'ArrowLeft' }), 'side');
    expect(component.sideWidth()).toBe(368);
    for (let step = 0; step < 40; step += 1) {
      component.resizeByKey(new KeyboardEvent('keydown', { key: 'ArrowRight', shiftKey: true }), 'list');
    }
    expect(component.listWidth()).toBe(480);
    fixture.detectChanges();
    expect(board.style.getPropertyValue('--list-w')).toBe('480px');

    component.resetWidths();
    expect(component.listWidth()).toBe(272);
    expect(component.sideWidth()).toBe(352);
    localStorage.removeItem('vettyou.record.panes');
    http.verify();
  });

  it('shows a job with its dates once and saves month dates as dates', async () => {
    const { fixture, http, page, component } = await render({ jobs: [WELDER] });

    const detail = page.querySelector('.detail') as HTMLElement;
    expect(detail.querySelector('h2')?.textContent).toContain('Welder');
    expect(detail.querySelector('.when')?.textContent).toContain('2024 – Present');
    expect(Array.from(detail.querySelectorAll('.bullets li')).map((li) => li.textContent?.trim())).toEqual([
      'Fabricated structural steel for commercial buildings',
    ]);
    expect(page.querySelector('.row .sub:last-child')?.textContent).toContain('2024 – Present');

    component.edit();
    fixture.detectChanges();
    expect(component.jobForm.controls.dates.value).toBe('2024 – Present');
    expect(component.jobForm.controls.body.value).toBe('- Fabricated structural steel for commercial buildings');

    component.jobForm.controls.dates.setValue('last spring');
    component.saveJob();
    fixture.detectChanges();
    http.expectNone('/api/v1/experiences/j1');
    expect(page.querySelector('.detail .field-error')?.textContent).toContain(
      'Write the dates like May 2025 – Present or 2024 – 2026.',
    );

    component.jobForm.controls.dates.setValue('Mar 2024 – Present');
    component.jobForm.controls.body.setValue('- Fabricated structural steel for commercial buildings\n- Checked each weld');
    component.saveJob();
    const put = http.expectOne('/api/v1/experiences/j1');
    expect(put.request.method).toBe('PUT');
    expect(put.request.body).toEqual({
      title: 'Welder',
      employer: 'Harbor Metal',
      location: 'Tacoma, WA',
      startDate: '2024-03-01',
      endDate: null,
      current: true,
      body: '- Fabricated structural steel for commercial buildings\n- Checked each weld',
    });
    put.flush({ ...WELDER, startDate: '2024-03-01', body: put.request.body.body, versions: [] });
    fixture.detectChanges();

    expect(component.editing()).toBe(false);
    expect(page.querySelector('.detail .when')?.textContent).toContain('Mar 2024 – Present');
    http.verify();
  });

  it('keeps a range written in years as words when the job is saved', async () => {
    const { fixture, http, component } = await render({ jobs: [WELDER] });

    component.edit();
    component.jobForm.controls.dates.setValue('2019 - 2024');
    component.saveJob();
    const put = http.expectOne('/api/v1/experiences/j1');
    expect(put.request.body.startDate).toBeNull();
    expect(put.request.body.current).toBe(false);
    expect(put.request.body.body).toBe('- Fabricated structural steel for commercial buildings\n2019 – 2024');
    put.flush({ ...WELDER, current: false, body: put.request.body.body, versions: [] });
    fixture.detectChanges();
    http.verify();
  });

  it('adds skills from one comma list and edits a line in place', async () => {
    const { fixture, http, page, component } = await render({
      entries: [entry('k1', 'accomplishment', 'Taught a new nurse the medication routine')],
    });

    component.skillDraft.setValue('triage, wound care, triage');
    component.addSkills();
    const posts = http.match('/api/v1/knowledge');
    expect(posts.map((post) => post.request.body.originalText)).toEqual(['triage', 'wound care']);
    expect(posts.every((post) => post.request.body.sourceType === 'skill')).toBe(true);
    posts.forEach((post, index) => post.flush(entry(`s${index}`, 'skill', post.request.body.originalText)));
    fixture.detectChanges();
    expect(page.querySelector('.chips')?.textContent).toContain('wound care');

    const line = component.writtenLines()[0];
    component.editLine(line);
    component.lineEdit.setValue('Taught two new nurses the medication routine');
    component.saveLine(line);
    const put = http.expectOne('/api/v1/knowledge/k1');
    expect(put.request.method).toBe('PUT');
    expect(put.request.body.originalText).toBe('Taught two new nurses the medication routine');
    put.flush({ ...line, originalText: 'Taught two new nurses the medication routine' });
    fixture.detectChanges();

    expect(page.querySelector('.lines')?.textContent).toContain('Taught two new nurses the medication routine');
    http.verify();
  });

  it('opens a project write-up in the reading pane', async () => {
    const { fixture, http } = await setup();
    http.expectOne('/api/v1/profile').flush(PROFILE);
    http.expectOne('/api/v1/experiences').flush([]);
    http.expectOne('/api/v1/educations').flush([]);
    http.expectOne('/api/v1/projects').flush([{ id: 'p1', name: 'Ward handbook', summary: 'Floor notes', setting: 'professional' }]);
    http.expectOne('/api/v1/skills').flush([]);
    http.expectOne('/api/v1/knowledge').flush([]);
    http.expectOne('/api/v1/projects/p1').flush({
      id: 'p1',
      name: 'Ward handbook',
      summary: 'Floor notes',
      repoUrl: '',
      liveUrl: '',
      setting: 'professional',
      sources: [],
      claims: [
        {
          id: 'c1',
          kind: 'feature',
          name: 'Kept a checklist',
          category: 'feature',
          quote: '- Kept a checklist the night shift uses before the supply order goes out',
          lineNumber: 4,
          sourceVersionId: 's1',
          planned: false,
          status: 'approved',
        },
      ],
    });
    await fixture.whenStable();
    fixture.detectChanges();

    const detail = (fixture.nativeElement as HTMLElement).querySelector('.detail')?.textContent ?? '';
    expect(detail).toContain('Ward handbook');
    expect(detail).toContain('Floor notes');
    expect(detail).toContain('Kept a checklist the night shift uses before the supply order goes out');
    http.verify();
  });

  it('keeps a signed-in account on the page when the record is refused', async () => {
    const { fixture, http } = await setup();
    http.expectOne('/api/v1/profile').flush({ message: 'no' }, { status: 401, statusText: 'Unauthorized' });
    http.expectOne('/api/v1/me').flush({ id: 'avery', email: 'avery@example.com' });
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Your record did not load');
    expect(text).not.toContain('Log in');
    http.verify();
  });

  it('asks a signed-out visitor to log in', async () => {
    await TestBed.configureTestingModule({
      imports: [ResumePage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    const fixture = TestBed.createComponent(ResumePage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/me').flush({ message: 'no' }, { status: 401, statusText: 'Unauthorized' });
    http.expectOne('/api/v1/profile').flush({ message: 'no' }, { status: 401, statusText: 'Unauthorized' });
    http.expectOne('/api/v1/me').flush({ message: 'no' }, { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Log in');
    http.verify();
  });
});
