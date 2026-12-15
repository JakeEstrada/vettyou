import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { KnowledgeEntry } from '../../core/api/knowledge-api';
import { EvidenceRecord } from './evidence-record';

function entry(id: string, title: string, text: string, status: KnowledgeEntry['status']): KnowledgeEntry {
  return {
    id,
    sourceType: 'accomplishment',
    employer: '',
    title,
    startDate: null,
    endDate: null,
    originalText: text,
    normalizedText: text,
    technologies: '',
    status,
    contentHash: id,
    createdAt: '2026-12-13T00:00:00Z',
    updatedAt: '2026-12-13T00:00:00Z',
  };
}

async function load() {
  await TestBed.configureTestingModule({
    imports: [EvidenceRecord],
    providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
  }).compileComponents();
  const fixture = TestBed.createComponent(EvidenceRecord);
  return { fixture, http: TestBed.inject(HttpTestingController), el: fixture.nativeElement as HTMLElement };
}

function buttons(li: Element): string[] {
  return Array.from(li.querySelectorAll('button')).map((button) => button.textContent?.trim() ?? '');
}

describe('EvidenceRecord', () => {
  it('offers approval only on a line that is still a candidate', async () => {
    const { fixture, http, el } = await load();
    http.expectOne('/api/v1/knowledge').flush([
      entry('1', 'Unit routine', 'Taught the new nurse the unit routine before the shift.', 'candidate'),
      entry('2', 'Weld test', 'Passed the 6G pipe weld test on the first try.', 'rejected'),
    ]);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(el.querySelector('h2')?.textContent).toBe('Your record');
    expect(el.textContent).toContain('until you approve it');
    const [nurse, welder] = Array.from(el.querySelectorAll('.entries li'));
    expect(nurse.textContent).toContain('candidate');
    expect(buttons(nurse)).toEqual(['Approve', 'Reject', 'Edit', 'Delete']);
    expect(buttons(welder)).toEqual(['Edit', 'Delete']);
    http.verify();
  });

  it('adds a line as a candidate and says so to the page around it', async () => {
    const { fixture, http, el } = await load();
    let changed = 0;
    fixture.componentInstance.changed.subscribe(() => changed++);
    http.expectOne('/api/v1/knowledge').flush([]);
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('.entries')).toBeNull();

    fixture.componentInstance.form.controls.originalText.setValue('Ran the evening intake desk for a 30-bed unit.');
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    const created = http.expectOne((request) => request.method === 'POST' && request.url === '/api/v1/knowledge');
    expect(created.request.body.originalText).toBe('Ran the evening intake desk for a 30-bed unit.');
    created.flush(entry('3', '', 'Ran the evening intake desk for a 30-bed unit.', 'candidate'));
    http
      .expectOne('/api/v1/knowledge')
      .flush([entry('3', '', 'Ran the evening intake desk for a 30-bed unit.', 'candidate')]);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(changed).toBe(1);
    expect(el.querySelector('.entries')?.textContent).toContain('Ran the evening intake desk');
    http.verify();
  });
});
