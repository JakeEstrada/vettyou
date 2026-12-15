import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { AdminPage } from './admin-page';

describe('AdminPage', () => {
  async function setup() {
    await TestBed.configureTestingModule({
      imports: [AdminPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    const fixture = TestBed.createComponent(AdminPage);
    const http = TestBed.inject(HttpTestingController);
    return { fixture, http };
  }

  it('lists account ids and leaves out a phone or password hash', async () => {
    const { fixture, http } = await setup();
    http.expectOne('/api/v1/ops/accounts').flush({
      accounts: [
        {
          id: '11111111-1111-1111-1111-111111111111',
          email: 'nurse-ops@example.com',
          createdAt: '2026-12-14T20:00:00Z',
          displayName: 'Harbor Welder',
          hasPassword: true,
          providers: ['github'],
          phone: '555-0142',
          passwordHash: '$2a$secret',
        },
      ],
    });
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('nurse-ops@example.com');
    expect(text).toContain('Harbor Welder');
    expect(text).toContain('11111111-1111-1111-1111-111111111111');
    expect(text).toContain('Password, GitHub');
    expect(text).not.toContain('555-0142');
    expect(text).not.toContain('$2a$secret');
    http.verify();
  });

  it('hides the list from an account the server refuses', async () => {
    const { fixture, http } = await setup();
    http.expectOne('/api/v1/ops/accounts').flush({ message: 'missing' }, { status: 404, statusText: 'Not Found' });
    await fixture.whenStable();
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('does not have the accounts view');
    http.verify();
  });
});
