import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { HomePage } from './home-page';

describe('HomePage', () => {
  it('shows a product homepage when nobody is signed in', async () => {
    await TestBed.configureTestingModule({
      imports: [HomePage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(HomePage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/profile').flush({ message: 'Sign in required.' }, { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Paste the job. Keep what you can prove.');
    expect(text).toContain('Sample record');
    expect(text).toContain('Registered nurse');
    expect(text).toContain("You're missing flight nursing");
    expect(text).toContain('Not a real person');
    expect(text).not.toContain('Jake Estrada');
    expect(text).toContain('never invents');
    expect(text).toContain('not an employer ATS score');
    expect(text).toContain('Create an account');
    expect(text).toContain('Log in');
    expect(text).toContain('never invents');
    http.verify();
  });

  it('shows ATS global when signed in', async () => {
    await TestBed.configureTestingModule({
      imports: [HomePage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(HomePage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/profile').flush({
      displayName: 'Sample User',
      email: '',
      phone: '',
      location: '',
      website: '',
      linkedin: '',
    });
    await fixture.whenStable();
    fixture.detectChanges();
    http.expectOne('/api/v1/jobs').flush([]);
    await fixture.whenStable();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('ATS global');
    expect(text).toContain('No matches yet');
    expect(text).toContain('Vettyou estimate');
    expect(text).not.toContain('ATS score:');
    http.verify();
  });
});
