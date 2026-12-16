import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { ResumePage } from './resume-page';

const PROFILE = {
  displayName: 'Ada Lovelace',
  email: 'ada@example.com',
  phone: '',
  location: '',
  website: '',
  linkedin: '',
};

function flushLibrary(http: HttpTestingController): void {
  http.expectOne('/api/v1/experiences').flush([]);
  http.expectOne('/api/v1/educations').flush([]);
  http.expectOne('/api/v1/projects').flush([]);
  http.expectOne('/api/v1/skills').flush([]);
  http.expectOne('/api/v1/jobs').flush([]);
  http.expectOne('/api/v1/knowledge').flush([]);
}

describe('ResumePage', () => {
  async function setup() {
    await TestBed.configureTestingModule({
      imports: [ResumePage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    const fixture = TestBed.createComponent(ResumePage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/me').flush({ id: 'ada', email: 'ada@example.com' });
    return { fixture, http };
  }

  it('sends a pasted resume and shows what was saved', async () => {
    const { fixture, http } = await setup();
    http.expectOne('/api/v1/profile').flush(PROFILE);
    flushLibrary(http);

    fixture.componentInstance.paste.setValue('Avery Chen\n\nEXPERIENCE\n\nEngineer\nAcme\n');
    fixture.componentInstance.pasteResume();

    const request = http.expectOne('/api/v1/resumes/import');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      fileName: 'pasted-resume.txt',
      body: 'Avery Chen\n\nEXPERIENCE\n\nEngineer\nAcme\n',
      encoding: 'text',
    });
    request.flush({
      profile: { displayName: 'Avery Chen', email: '', phone: '', location: '', website: '', linkedin: '' },
      jobs: [{ id: 'j1', label: 'Engineer at Acme' }],
      projects: [],
      schools: [],
      skipped: [],
      reviewLines: [],
    });
    http.expectOne('/api/v1/profile').flush(PROFILE);
    flushLibrary(http);
    await fixture.whenStable();

    expect(fixture.componentInstance.result()?.jobs.map((job) => job.label)).toEqual(['Engineer at Acme']);
    http.verify();
  });

  it('sends every dropped file before it reloads the master resume', async () => {
    const { fixture, http } = await setup();
    http.expectOne('/api/v1/profile').flush(PROFILE);
    flushLibrary(http);

    fixture.componentInstance.importFiles([
      { fileName: 'nurse-resume.txt', body: 'resume', encoding: 'text' },
      { fileName: 'README.md', body: '# Ward Notes', encoding: 'text' },
      { fileName: 'note.txt', body: 'Dear hiring team, I looked after patients.', encoding: 'text' },
    ]);

    const resume = http.expectOne('/api/v1/resumes/import');
    expect(resume.request.body.fileName).toBe('nurse-resume.txt');
    resume.flush({
      profile: PROFILE,
      jobs: [{ id: 'j1', label: 'Nurse at City Hospital' }],
      projects: [],
      schools: [],
      skipped: [],
      reviewLines: [],
      kind: 'resume',
    });
    const notes = http.expectOne('/api/v1/resumes/import');
    expect(notes.request.body.fileName).toBe('README.md');
    notes.flush({
      profile: PROFILE,
      jobs: [],
      projects: [{ id: 'p1', label: 'Ward Notes' }],
      schools: [],
      skipped: [],
      reviewLines: [],
      kind: 'readme',
    });
    const letter = http.expectOne('/api/v1/resumes/import');
    expect(letter.request.body.fileName).toBe('note.txt');
    letter.flush({
      profile: PROFILE,
      jobs: [],
      projects: [],
      schools: [],
      skipped: [],
      reviewLines: [{ id: 'k1', label: 'note' }],
      kind: 'cover_letter',
    });
    http.expectOne('/api/v1/profile').flush(PROFILE);
    flushLibrary(http);
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).querySelector('.upload-master')?.textContent ?? '';
    expect(text).toContain('Stored 1 document, 1 project write-up, 1 cover letter.');
    http.verify();
  });

  it('leads with the upload for a new account and keeps it there after an upload', async () => {
    const { fixture, http } = await setup();
    http.expectOne('/api/v1/profile').flush(PROFILE);
    flushLibrary(http);
    await fixture.whenStable();
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const upload = el.querySelector('.upload-master') as HTMLElement;
    expect(upload.querySelector('app-resume-drop')).not.toBeNull();
    expect(el.querySelector('#skills-heading')?.textContent).toContain('Skills');
    expect(el.querySelector('#experience-heading')?.textContent).toContain('Experience');
    expect(el.querySelector('#projects-heading')?.textContent).toContain('Projects');
    expect(el.querySelector('#titles-heading')?.textContent).toContain('Titles');
    expect(el.querySelector('#awards-heading')?.textContent).toContain('Awards');
    expect(el.querySelector('input[autocomplete="name"]')).toBeNull();
    expect(el.querySelector('.sheet')).toBeNull();
    expect(el.querySelector('app-resume-sheet')).toBeNull();
    expect(el.querySelector('details.upload')).toBeNull();

    fixture.componentInstance.paste.setValue('Avery Chen\n\nEXPERIENCE\n\nEngineer\nAcme\n');
    fixture.componentInstance.pasteResume();
    http.expectOne('/api/v1/resumes/import').flush({
      profile: { displayName: 'Avery Chen', email: '', phone: '', location: '', website: '', linkedin: '' },
      jobs: [{ id: 'j1', label: 'Engineer at Acme' }],
      projects: [],
      schools: [],
      skipped: [],
      reviewLines: [],
    });
    http.expectOne('/api/v1/profile').flush(PROFILE);
    http.expectOne('/api/v1/experiences').flush([
      { id: 'j1', employer: 'Acme', title: 'Engineer', startDate: null, endDate: null, current: true },
    ]);
    http.expectOne('/api/v1/educations').flush([]);
    http.expectOne('/api/v1/projects').flush([]);
    http.expectOne('/api/v1/skills').flush([]);
    http.expectOne('/api/v1/jobs').flush([]);
    http.expectOne('/api/v1/knowledge').flush([]);
    http.expectOne('/api/v1/experiences/j1').flush({
      id: 'j1',
      employer: 'Acme',
      title: 'Engineer',
      location: '',
      startDate: null,
      endDate: null,
      current: true,
      body: '',
      versions: [],
    });
    await fixture.whenStable();
    fixture.detectChanges();

    expect(el.querySelector('.upload-master')?.textContent).toContain('Stored 1 document.');
    http.verify();
  });

  it('shows a job line on the page as it is typed, and saves that write-up', async () => {
    const { fixture, http } = await setup();
    http.expectOne('/api/v1/profile').flush(PROFILE);
    http.expectOne('/api/v1/experiences').flush([
      { id: 'j1', employer: 'Acme', title: 'Engineer', startDate: '2020-01-01', endDate: null, current: true },
    ]);
    http.expectOne('/api/v1/educations').flush([]);
    http.expectOne('/api/v1/projects').flush([]);
    http.expectOne('/api/v1/skills').flush([]);
    http.expectOne('/api/v1/jobs').flush([]);
    http.expectOne('/api/v1/knowledge').flush([]);
    http.expectOne('/api/v1/experiences/j1').flush({
      id: 'j1',
      employer: 'Acme',
      title: 'Engineer',
      location: 'Remote',
      startDate: '2020-01-01',
      endDate: null,
      current: true,
      body: 'Shipped the billing screen',
      versions: [],
    });
    await fixture.whenStable();
    fixture.detectChanges();

    const page = fixture.nativeElement as HTMLElement;
    expect(page.querySelector('.sheet')).toBeNull();
    expect(page.querySelector('#experience-heading')?.textContent).toContain('Experience');
    expect(page.querySelector('input[autocomplete="name"]')).toBeNull();
    expect(fixture.componentInstance.bodyControl('j1').value).toContain('Shipped the billing screen');
    expect((page.querySelector('input[type="date"]') as HTMLInputElement).value).toBe('2020-01-01');
    expect(page.querySelector('.upload-master app-resume-drop')).not.toBeNull();

    fixture.componentInstance.bodyControl('j1').setValue('Shipped the billing screen\nAdded audit logs');
    fixture.componentInstance.jobForms.controls['j1'].controls.startDate.setValue('2019-06-01');
    fixture.detectChanges();
    expect(fixture.componentInstance.dirty()).toBe(true);

    fixture.componentInstance.save();
    const put = http.expectOne('/api/v1/experiences/j1');
    expect(put.request.method).toBe('PUT');
    expect(put.request.body.body).toContain('Added audit logs');
    expect(put.request.body.startDate).toBe('2019-06-01');
    put.flush({
      id: 'j1',
      employer: 'Acme',
      title: 'Engineer',
      location: 'Remote',
      startDate: '2020-01-01',
      endDate: null,
      current: true,
      body: 'Shipped the billing screen\nAdded audit logs',
      versions: [],
    });
    await fixture.whenStable();
    expect(fixture.componentInstance.dirty()).toBe(false);
    http.verify();
  });

  it('shows a project write-up that is still waiting for approval', async () => {
    const { fixture, http } = await setup();
    http.expectOne('/api/v1/profile').flush(PROFILE);
    http.expectOne('/api/v1/experiences').flush([]);
    http.expectOne('/api/v1/educations').flush([]);
    http.expectOne('/api/v1/projects').flush([
      { id: 'p1', name: 'Ward handbook', summary: 'Floor notes', setting: 'professional' },
    ]);
    http.expectOne('/api/v1/skills').flush([]);
    http.expectOne('/api/v1/jobs').flush([]);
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
          status: 'candidate',
        },
      ],
    });
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Ward handbook');
    expect(text).toContain('Floor notes');
    expect(text).not.toContain('Summary');
    expect(text).toContain('Kept a checklist the night shift uses before the supply order goes out');
    expect(text).not.toContain('No write-up was found');
    http.verify();
  });

  it('keeps a signed-in account on the page when the resume library is refused', async () => {
    const { fixture, http } = await setup();
    http.expectOne('/api/v1/profile').flush({ message: 'no' }, { status: 401, statusText: 'Unauthorized' });
    http.expectOne('/api/v1/me').flush({ id: 'ada', email: 'ada@example.com' });
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Your resume did not load');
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
