import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { KnowledgePage } from './knowledge-page';

describe('KnowledgePage', () => {
  it('shows an empty record and a candidate that still needs approval', async () => {
    await TestBed.configureTestingModule({
      imports: [KnowledgePage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(KnowledgePage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/knowledge').flush([
      {
        id: '1',
        sourceType: 'accomplishment',
        employer: '',
        title: 'Unit routine',
        startDate: null,
        endDate: null,
        originalText: 'Taught the new nurse the unit routine before the shift.',
        normalizedText: 'Taught the new nurse the unit routine before the shift.',
        technologies: '',
        status: 'candidate',
        contentHash: 'abc',
        createdAt: '2026-12-13T00:00:00Z',
        updatedAt: '2026-12-13T00:00:00Z',
      },
    ]);
    await fixture.whenStable();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('candidate');
    expect(text).toContain('Taught the new nurse the unit routine before the shift.');
    expect(text).toContain('Approve');
    expect(text).toContain('until you approve it');
    http.verify();
  });
});
