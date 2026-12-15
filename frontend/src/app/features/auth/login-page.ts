import { Component, inject, signal } from '@angular/core';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { switchMap } from 'rxjs';

import { Session } from '../../core/auth/session';
import { StartPage } from '../../core/auth/start-page';
import { applyServerErrors, credentialsForm } from './credentials-form';
import { socialErrorMessage } from './social-error';
import { SocialSignIn } from './social-sign-in';

@Component({
  selector: 'app-login-page',
  imports: [ReactiveFormsModule, RouterLink, SocialSignIn],
  templateUrl: './login-page.html',
})
export class LoginPage {
  private readonly session = inject(Session);

  private readonly router = inject(Router);

  private readonly start = inject(StartPage);

  readonly form = credentialsForm();

  readonly formError = signal('');

  readonly socialError = socialErrorMessage(inject(ActivatedRoute).snapshot.queryParamMap.get('error'));

  submit(): void {
    this.formError.set('');
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.session
      .login(this.form.getRawValue())
      .pipe(switchMap(() => this.start.after()))
      .subscribe({
        next: (url) => {
          void this.router.navigateByUrl(url);
        },
        error: (error: unknown) => applyServerErrors(this.form, error, this.formError),
      });
  }
}
