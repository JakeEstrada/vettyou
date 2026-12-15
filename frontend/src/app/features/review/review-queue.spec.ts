import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { ReviewQueue } from './review-queue';

async function load() {
  await TestBed.configureTestingModule({
    imports: [ReviewQueue],
    providers: [provideHttpClient(), provideHttpClientTesting()],
  }).compileComponents();
  const fixture = TestBed.createComponent(ReviewQueue);
  return { fixture, http: TestBed.inject(HttpTestingController) };
}

describe('ReviewQueue', () => {
  it('lists a nurse claim and a welding note without mixing them into one action', async () => {
    const { fixture, http } = await load();
    let decided = 0;
    fixture.componentInstance.decided.subscribe(() => decided++);
    http.expectOne('/api/v1/review').flush([
      {
        source: 'claim',
        id: 'c1',
        label: 'Taught a new nurse the medication routine',
        text: 'Taught a new nurse the medication routine before the shift.',
        detail: 'Unit notes',
      },
      {
        source: 'knowledge',
        id: 'k1',
        label: 'Welder',
        text: 'Fabricated structural steel for commercial buildings and checked each weld.',
        detail: 'accomplishment',
      },
    ]);
    await fixture.whenStable();
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('h2')?.textContent?.replace(/\s+/g, ' ').trim()).toBe('Waiting on you 2');
    expect(el.textContent).toContain('Taught a new nurse the medication routine');

    const welding = el.querySelectorAll('li')[1];
    Array.from(welding.querySelectorAll('button'))
      .find((button) => button.textContent?.trim() === 'Reject')!
      .click();
    const decision = http.expectOne('/api/v1/knowledge/k1/decision');
    expect(decision.request.body).toEqual({ decision: 'rejected' });
    decision.flush({ id: 'k1', status: 'rejected' });
    await fixture.whenStable();
    fixture.detectChanges();

    expect(el.textContent).not.toContain('structural steel');
    expect(el.textContent).toContain('Taught a new nurse the medication routine');
    expect(decided).toBe(1);
    http.verify();
  });

  it('shows nothing when no line is waiting', async () => {
    const { fixture, http } = await load();
    http.expectOne('/api/v1/review').flush([]);
    await fixture.whenStable();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent?.trim()).toBe('');
    http.verify();
  });
});
