import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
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
import { PASSWORD_POLICY, passwordValidators } from '../../core/forms/password.validator';
import { ToastService } from '../../core/services/toast.service';

@Component({
  selector: 'app-register-page',
  imports: [ReactiveFormsModule, RouterLink, GoogleButtonComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './register-page.component.html',
  styleUrl: './register-page.component.scss',
})
export class RegisterPageComponent {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(AuthService);
  private readonly flow = inject(SignInFlow);
  private readonly toast = inject(ToastService);
  readonly passwordPolicy = PASSWORD_POLICY;
  readonly pending = signal(false);
  readonly error = signal('');
  readonly showPassword = signal(false);
  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(100), Validators.pattern(/^[^<>]*$/)]],
    email: ['', [Validators.required, emailValidator()]],
    password: ['', passwordValidators()],
  });
  showError(name: 'name' | 'email' | 'password'): boolean {
    const c = this.form.controls[name];
    return c.invalid && (c.touched || c.dirty);
  }
  fieldError(name: 'name' | 'email' | 'password', fallback: string): string {
    if (name === 'email') return emailErrorMessage(this.form.controls.email);
    return serverFieldError(this.form.controls[name], fallback);
  }
  nameHint(): string {
    return this.form.controls.name.hasError('required')
      ? 'Please enter your name.'
      : 'Use at most 100 characters, without < or >.';
  }
  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.pending()) return;
    clearApiFieldErrors(this.form);
    this.pending.set(true);
    const { name, email, password } = this.form.getRawValue();
    this.service.register({ name: name.trim(), email: normaliseEmail(email), password }).subscribe({
      next: (result) => {
        this.toast.show('Welcome to RigForge! We sent a verification link to your email. Verify it to place orders.');
        this.finish(result);
      },
      error: (e) => {
        const mapped = applyApiFieldErrors(this.form, e);
        this.error.set(mapped ? '' : apiErrorMessage(e, 'We could not create your account.'));
        this.pending.set(false);
      },
    });
  }

  /** Used by both the registration form and the Google button. */
  finish(result: AuthResult): void {
    void this.flow.complete(result, null).then(() => this.pending.set(false));
  }
}
