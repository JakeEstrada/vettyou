import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';

import { InterviewPage } from './interview-page';

describe('InterviewPage', () => {
  async function setup() {
    await TestBed.configureTestingModule({
      imports: [InterviewPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: 'jp1' }) } } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(InterviewPage);
    const http = TestBed.inject(HttpTestingController);
    return { fixture, http };
  }

  it('saves an answer to the record and points to it there', async () => {
    const { fixture, http } = await setup();
    http.expectOne({ method: 'GET', url: '/api/v1/jobs/jp1/interview' }).flush([
      {
        id: 'q1',
        postingId: 'jp1',
        requirementId: 'wound',
        requirementText: 'Provide wound care',
        support: 'missing',
        question: 'The posting says "Provide wound care". That work is not in your saved record.',
        status: 'open',
        setting: null,
        knowledgeEntryId: null,
        knowledgeStatus: null,
      },
    ]);
    http.expectOne({ method: 'POST', url: '/api/v1/jobs/jp1/interview' }).flush([
      {
        id: 'q1',
        postingId: 'jp1',
        requirementId: 'wound',
        requirementText: 'Provide wound care',
        support: 'missing',
        question: 'The posting says "Provide wound care". That work is not in your saved record.',
        status: 'open',
        setting: null,
        knowledgeEntryId: null,
        knowledgeStatus: null,
      },
    ]);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Provide wound care');
    expect(element.textContent).not.toContain('clinic-note');

    fixture.componentInstance.draft('q1').controls.originalText.setValue('I provided wound care on a medical unit.');
    fixture.detectChanges();
    (element.querySelector('button.btn') as HTMLButtonElement).click();
    const save = http.expectOne('/api/v1/jobs/jp1/interview/q1/answers');
    expect(save.request.body).toEqual({
      setting: 'professional',
      originalText: 'I provided wound care on a medical unit.',
    });
    save.flush({
      id: 'q1',
      postingId: 'jp1',
      requirementId: 'wound',
      requirementText: 'Provide wound care',
      support: 'missing',
      question: 'The posting says "Provide wound care".',
      status: 'answered',
      setting: 'professional',
      knowledgeEntryId: 'k1',
      knowledgeStatus: 'approved',
    });
    fixture.detectChanges();
    expect(element.textContent).toContain('Saved to your record as professional work.');
    expect(element.querySelector('a[href="/resume"]')).not.toBeNull();
    expect(element.textContent).toContain('theoretical does not raise your Vettyou estimate');
    expect(element.textContent).not.toContain('candidate');
    http.verify();
  });

  it('hides another account’s posting', async () => {
    const { fixture, http } = await setup();
    http.expectOne({ method: 'GET', url: '/api/v1/jobs/jp1/interview' }).flush(
      { message: 'Resource was not found' },
      { status: 404, statusText: 'Not Found' },
    );
    http.expectNone({ method: 'POST', url: '/api/v1/jobs/jp1/interview' });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('not on this account');
    http.verify();
  });

  it('asks a signed-out visitor to authenticate and does not post', async () => {
    const { fixture, http } = await setup();
    http.expectOne({ method: 'GET', url: '/api/v1/jobs/jp1/interview' }).flush(
      { message: 'Authentication is required' },
      { status: 401, statusText: 'Unauthorized' },
    );
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Authentication is required');
    http.expectNone({ method: 'POST', url: '/api/v1/jobs/jp1/interview' });
    http.verify();
  });
});
