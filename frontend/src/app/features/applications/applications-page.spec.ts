import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { ApplicationsPage } from './applications-page';

describe('ApplicationsPage', () => {
  it('shows recorded status counts and says they do not explain an employer decision', async () => {
    await TestBed.configureTestingModule({
      imports: [ApplicationsPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(ApplicationsPage);
    fixture.detectChanges();
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/applications').flush([]);
    http.expectOne('/api/v1/applications/summary').flush({
      counts: {
        draft: 0,
        applied: 2,
        rejected: 1,
        moving_forward: 0,
        interview: 0,
        offer: 0,
        withdrawn: 0,
        no_reply: 1,
      },
      unanswered: 1,
      rejectionRate: 100,
      note: 'These are counts of statuses you saved. Unanswered applications are not in the rejection rate. The counts do not show why an employer decided.',
    });
    http.expectOne('/api/v1/jobs').flush([]);
    await fixture.whenStable();
    fixture.detectChanges();
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('do not show why an employer decided');
    expect(text).toContain('Unanswered: 1');
    expect(text).toContain('100%');
    http.verify();
  });
});
