import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { DifferentPage } from './different-page';

describe('DifferentPage', () => {
  it('introduces Limmy and how Vettyou compares a record', () => {
    TestBed.configureTestingModule({ imports: [DifferentPage], providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(DifferentPage);
    fixture.detectChanges();
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';

    expect(fixture.nativeElement.querySelector('h1')?.textContent).toBe('What makes Vettyou different');
    expect(text).toContain('You are better than your resume.');
    expect(text).toContain('dimension where you already have the perfect job');
    expect(text).toContain('trained on recruiter data and on resumes that worked');
    expect(text).toContain('plain English');
    expect(text).toContain('metrics');
    expect(text).toContain('shine through for each specific job');
    expect(text).toContain('transcend to the higher levels of existence');
    expect(text).toContain('not trying to hack an applicant tracking system');
    expect(text).toContain('where you are recognized');
    expect(text).toContain('stored as vectors');
    expect(text).toContain('where you are noticed');
    expect(text).toContain('adapt your skillset');
    expect(text).toContain('valued the most');
    expect(text).toContain('AI harness');
    expect(text).not.toContain('@');
  });
});
