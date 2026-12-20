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
  readonly pending = signal(false);
  readonly error = signal('');
  readonly showPassword = signal(false);
  readonly form = this.fb.nonNullable.group({
    name: ['', Validators.required],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(8)]],
  });
  showError(name: 'name' | 'email' | 'password'): boolean {
    const c = this.form.controls[name];
    return c.invalid && (c.touched || c.dirty);
  }
  fieldError(name: 'name' | 'email' | 'password', fallback: string): string {
    return serverFieldError(this.form.controls[name], fallback);
  }
  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.pending()) return;
    clearApiFieldErrors(this.form);
    this.pending.set(true);
    this.service.register(this.form.getRawValue()).subscribe({
      next: (result) => this.finish(result),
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
