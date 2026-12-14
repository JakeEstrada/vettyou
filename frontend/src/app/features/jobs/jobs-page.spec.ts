import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';

import { JobsPage } from './jobs-page';

describe('JobsPage', () => {
  it('sends the pasted posting and opens its package page', async () => {
    await TestBed.configureTestingModule({
      imports: [JobsPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(JobsPage);
    const http = TestBed.inject(HttpTestingController);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    http.expectOne('/api/v1/jobs').flush([]);
    await fixture.whenStable();

    const page = fixture.componentInstance;
    page.submit();
    expect(page.formError()).toBe('Paste a job posting or enter its URL.');
    http.expectNone((request) => request.method === 'POST');

    page.form.controls.body.setValue('Frontend Engineer\nRequirements: React');
    page.submit();
    const create = http.expectOne((request) => request.method === 'POST' && request.url === '/api/v1/jobs');
    expect(create.request.body).toEqual({ body: 'Frontend Engineer\nRequirements: React' });
    create.flush({ id: 'jp1', title: '', company: '', status: 'reading', createdAt: '' });

    expect(navigate).toHaveBeenCalledWith(['/jobs', 'jp1', 'package'], {});
    http.verify();
  });

  it('carries the AI-enhanced choice to the package page', async () => {
    await TestBed.configureTestingModule({
      imports: [JobsPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(JobsPage);
    const http = TestBed.inject(HttpTestingController);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    http.expectOne('/api/v1/jobs').flush([]);
    await fixture.whenStable();
    fixture.detectChanges();

    const radio = fixture.nativeElement.querySelector('input[type="radio"][value="ai"]') as HTMLInputElement;
    expect(radio.closest('fieldset')?.querySelector('legend')?.textContent).toContain('Resume');
    radio.click();
    const page = fixture.componentInstance;
    expect(page.form.controls.mode.value).toBe('ai');
    page.form.controls.body.setValue('Line Cook at Harbor Diner\nRequired: food safety card');
    page.submit();
    http
      .expectOne((request) => request.method === 'POST' && request.url === '/api/v1/jobs')
      .flush({ id: 'jp2', title: '', company: '', status: 'reading', createdAt: '' });
    expect(navigate).toHaveBeenCalledWith(['/jobs', 'jp2', 'package'], { queryParams: { mode: 'ai' } });
    http.verify();
  });

  it('keeps a blocked job URL and asks for the description', async () => {
    await TestBed.configureTestingModule({
      imports: [JobsPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(JobsPage);
    const http = TestBed.inject(HttpTestingController);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    http.expectOne('/api/v1/jobs').flush([]);
    await fixture.whenStable();

    const page = fixture.componentInstance;
    page.form.controls.url.setValue('https://www.linkedin.com/jobs/view/55');
    page.submit();
    const fetch = http.expectOne((request) => request.method === 'POST' && request.url === '/api/v1/jobs/from-url');
    expect(fetch.request.body).toEqual({ url: 'https://www.linkedin.com/jobs/view/55' });
    fetch.flush({
      outcome: 'paste_required',
      posting: null,
      duplicate: false,
      postingVersion: 0,
      provider: 'linkedin',
      sourceUrl: 'https://www.linkedin.com/jobs/view/55',
      canonicalUrl: 'https://www.linkedin.com/jobs/view/55',
      externalJobId: '',
      message: 'LinkedIn does not let Vettyou read this posting. Paste the job description.',
    });
    await fixture.whenStable();
    expect(page.formError()).toContain('Paste the job description');

    page.form.controls.body.setValue('Registered Nurse at County Clinic');
    page.submit();
    const create = http.expectOne((request) => request.method === 'POST' && request.url === '/api/v1/jobs');
    expect(create.request.body).toEqual({
      body: 'Registered Nurse at County Clinic',
      sourceUrl: 'https://www.linkedin.com/jobs/view/55',
    });
    create.flush({ id: 'jp1', title: '', company: '', status: 'reading', createdAt: '' });
    expect(navigate).toHaveBeenCalledWith(['/jobs', 'jp1', 'package'], {});
    http.verify();
  });

  it('deletes an earlier posting', async () => {
    await TestBed.configureTestingModule({
      imports: [JobsPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(JobsPage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/jobs').flush([
      { id: 'jp1', title: 'Engineer', company: 'Acme', status: 'ready', createdAt: '' },
    ]);
    await fixture.whenStable();

    fixture.componentInstance.remove('jp1');
    const deleted = http.expectOne((request) => request.method === 'DELETE' && request.url === '/api/v1/jobs/jp1');
    deleted.flush(null);
    await fixture.whenStable();
    expect(fixture.componentInstance.postings()).toEqual([]);
    http.verify();
  });
});
