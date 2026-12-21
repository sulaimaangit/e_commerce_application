import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthResult } from './auth.models';
import { AuthService } from './auth.service';
import { GoogleButtonComponent } from './google-button.component';
import { SignInFlow } from './sign-in-flow.service';
import {
  apiErrorMessage,
  applyApiFieldErrors,
  clearApiFieldErrors,
  serverFieldError,
} from '../../core/forms/api-field-errors';
import { emailErrorMessage, emailValidator, normaliseEmail } from '../../core/forms/email.validator';

@Component({
  selector: 'app-login-page',
  imports: [ReactiveFormsModule, RouterLink, GoogleButtonComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './login-page.component.html',
  styleUrl: './login-page.component.scss',
})
export class LoginPageComponent {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  private readonly flow = inject(SignInFlow);
  readonly pending = signal(false);
  readonly error = signal('');
  readonly showPassword = signal(false);
  readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, emailValidator()]],
    password: ['', Validators.required],
  });
  showError(name: 'email' | 'password'): boolean {
    const control = this.form.controls[name];
    return control.invalid && (control.touched || control.dirty);
  }
  fieldError(name: 'email' | 'password', fallback: string): string {
    if (name === 'email') return emailErrorMessage(this.form.controls.email);
    return serverFieldError(this.form.controls[name], fallback);
  }
  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.pending()) return;
    clearApiFieldErrors(this.form);
    this.pending.set(true);
    this.error.set('');
    const { email, password } = this.form.getRawValue();
    this.authService.login({ email: normaliseEmail(email), password }).subscribe({
      next: (result) => this.finish(result),
      error: (e) => {
        const mapped = applyApiFieldErrors(this.form, e);
        this.error.set(
          mapped
            ? ''
            : apiErrorMessage(e, 'We could not sign you in. Check your details and try again.'),
        );
        this.pending.set(false);
      },
    });
  }

  /** Used by both the password form and the Google button. */
  finish(result: AuthResult): void {
    void this.flow.complete(result, this.route.snapshot.queryParamMap.get('returnUrl')).then(() => this.pending.set(false));
  }
}
