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

  it('leads with the upload for a new account and keeps it there after an upload', async () => {
    const { fixture, http } = await setup();
    http.expectOne('/api/v1/profile').flush(PROFILE);
    flushLibrary(http);
    await fixture.whenStable();
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const start = el.querySelector('.start') as HTMLElement;
    expect(start.querySelector('h2')?.textContent).toBe('Start with your resume');
    expect(start.querySelector('app-resume-drop')).not.toBeNull();
    expect(start.compareDocumentPosition(el.querySelector('.switch')!) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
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

    expect(el.querySelector('.start')?.textContent).toContain('Saved from this resume');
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

    const sheet = () => fixture.nativeElement.querySelector('.sheet') as HTMLElement;
    expect(sheet().querySelector('.mast')).toBeNull();
    expect(sheet().querySelector('h2')?.textContent).toContain('Ada Lovelace');
    expect(sheet().textContent).toContain('Professional Experience');
    expect(sheet().textContent).toContain('Shipped the billing screen');
    expect(fixture.nativeElement.querySelector('.start')).toBeNull();
    expect(fixture.nativeElement.querySelector('details.upload summary')?.textContent).toBe('Upload a resume');

    fixture.componentInstance.bodyControl('j1').setValue('Shipped the billing screen\nAdded audit logs');
    fixture.detectChanges();
    expect(sheet().textContent).toContain('Added audit logs');
    expect(fixture.componentInstance.dirty()).toBe(true);

    fixture.componentInstance.save();
    const put = http.expectOne('/api/v1/experiences/j1');
    expect(put.request.method).toBe('PUT');
    expect(put.request.body.body).toContain('Added audit logs');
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
