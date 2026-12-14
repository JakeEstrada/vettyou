import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { ReviewPage } from './review-page';

describe('ReviewPage', () => {
  it('lists a nurse claim and a welding note without mixing them into one action', async () => {
    await TestBed.configureTestingModule({
      imports: [ReviewPage],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    const fixture = TestBed.createComponent(ReviewPage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/review').flush([
      {
        source: 'claim',
        id: 'c1',
        label: 'Taught a new nurse the medication routine',
        text: 'Taught a new nurse the medication routine before the shift.',
        detail: 'Unit notes',
      },
    ]);
    await fixture.whenStable();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Taught a new nurse the medication routine');
    expect(text).not.toContain('structural steel');

    fixture.componentInstance.decide(
      {
        source: 'knowledge',
        id: 'k1',
        label: 'Welder',
        text: 'Fabricated structural steel for commercial buildings and checked each weld.',
        detail: 'accomplishment',
      },
      'rejected',
    );
    const decision = http.expectOne('/api/v1/knowledge/k1/decision');
    expect(decision.request.body).toEqual({ decision: 'rejected' });
    decision.flush({ id: 'k1', status: 'rejected' });
    await fixture.whenStable();
    http.verify();
  });
});
