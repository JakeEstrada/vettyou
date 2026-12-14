import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { LearningPage } from './learning-page';

describe('LearningPage', () => {
  it('shows a gap and saves a mark without calling the knowledge record', async () => {
    await TestBed.configureTestingModule({
      imports: [LearningPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(LearningPage);
    fixture.detectChanges();
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/learning').flush({
      gaps: [{ skill: 'wound care', importance: 'required', postings: 2, mark: null }],
      note: 'A learning mark is not experience. It does not enter the record and it does not change a score.',
    });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('not experience');
    expect(fixture.nativeElement.textContent).toContain('wound care');
    const select = fixture.nativeElement.querySelector('select') as HTMLSelectElement;
    select.value = 'learning';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('form') as HTMLFormElement).requestSubmit();
    const saved = http.expectOne('/api/v1/learning');
    expect(saved.request.method).toBe('PUT');
    expect(saved.request.body).toEqual({ skill: 'wound care', importance: 'required', status: 'learning' });
    saved.flush({ skill: 'wound care', importance: 'required', postings: 2, mark: 'learning' });
    await fixture.whenStable();
    http.verify();
  });
});
