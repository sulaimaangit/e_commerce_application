import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { apiErrorMessage, applyApiFieldErrors, clearApiFieldErrors } from '../../core/forms/api-field-errors';
import { emailErrorMessage, emailValidator, normaliseEmail } from '../../core/forms/email.validator';
import { AUTH_CARD_STYLES } from './auth-card-styles';
import { AuthService } from './auth.service';

/** Asks for a reset link. The answer is the same whether or not the address has an account. */
@Component({
  selector: 'app-forgot-password-page',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: AUTH_CARD_STYLES,
  template: `
    <section class="card">
      <span class="eyebrow">Account help</span>
      <h1>Forgot your password?</h1>
      @if (sent()) {
        <p class="success" role="status">
          If an account exists for <strong>{{ sentTo() }}</strong>, we've sent a link to reset the password. It
          expires in 30 minutes and works once.
        </p>
        <p class="hint">Nothing in your inbox? Check spam, or try again in a minute.</p>
        <div class="actions">
          <button class="button button-secondary" type="button" (click)="sent.set(false)">Use a different address</button>
          <a class="button" routerLink="/auth/login">Back to sign in</a>
        </div>
      } @else {
        <p>Enter the email address you signed up with and we'll send you a link to choose a new password.</p>
        <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
          <label for="fp-email">Email address</label>
          <input id="fp-email" type="email" formControlName="email" autocomplete="email" inputmode="email"
            [attr.aria-invalid]="showError()" />
          @if (showError()) { <small class="alert">{{ message() }}</small> }
          @if (error()) { <p class="alert" role="alert">{{ error() }}</p> }
          <div class="actions">
            <button class="button" type="submit" [disabled]="pending()">{{ pending() ? 'Sending…' : 'Send reset link' }}</button>
            <a class="button button-secondary" routerLink="/auth/login">Back to sign in</a>
          </div>
        </form>
      }
    </section>
  `,
})
export class ForgotPasswordPageComponent {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(AuthService);

  readonly pending = signal(false);
  readonly sent = signal(false);
  readonly sentTo = signal('');
  readonly error = signal('');
  readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, emailValidator()]],
  });

  showError(): boolean {
    const control = this.form.controls.email;
    return control.invalid && (control.touched || control.dirty);
  }
  message(): string {
    return emailErrorMessage(this.form.controls.email);
  }

  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.pending()) return;
    clearApiFieldErrors(this.form);
    this.error.set('');
    this.pending.set(true);
    const email = normaliseEmail(this.form.controls.email.value);
    this.service.forgotPassword(email).subscribe({
      next: () => {
        this.pending.set(false);
        this.sentTo.set(email);
        this.sent.set(true);
      },
      error: (e) => {
        this.pending.set(false);
        const mapped = applyApiFieldErrors(this.form, e);
        this.error.set(mapped ? '' : apiErrorMessage(e, 'We could not send the email. Please try again.'));
      },
    });
  }
}
