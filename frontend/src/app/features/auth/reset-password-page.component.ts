import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { apiErrorMessage, applyApiFieldErrors, clearApiFieldErrors, serverFieldError } from '../../core/forms/api-field-errors';
import { AuthState } from '../../core/services/auth-state.service';
import { AUTH_CARD_STYLES } from './auth-card-styles';
import { AuthService } from './auth.service';

const POLICY = 'Use 8 to 72 characters with at least one letter and one number.';

/** Where the link in the reset email lands: choose a new password. */
@Component({
  selector: 'app-reset-password-page',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: AUTH_CARD_STYLES,
  template: `
    <section class="card">
      <span class="eyebrow">Account help</span>
      @if (done()) {
        <h1>Password changed</h1>
        <p class="success" role="status">
          Your password has been changed and you've been signed out everywhere. Sign in with your new password.
        </p>
        <div class="actions"><a class="button" routerLink="/auth/login">Sign in</a></div>
      } @else if (!token()) {
        <h1>This link can't be used</h1>
        <p class="alert" role="alert">This link is incomplete. Open the link from your email again.</p>
        <div class="actions"><a class="button" routerLink="/auth/forgot-password">Request a new link</a></div>
      } @else if (linkProblem()) {
        <h1>This link can't be used</h1>
        <p class="alert" role="alert">{{ linkProblem() }}</p>
        <p>Reset links work once and expire after 30 minutes.</p>
        <div class="actions"><a class="button" routerLink="/auth/forgot-password">Request a new link</a></div>
      } @else {
        <h1>Choose a new password</h1>
        <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
          <label for="rp-new">New password</label>
          <input id="rp-new" type="password" formControlName="newPassword" autocomplete="new-password" />
          <small class="hint">{{ policy }}</small>
          @if (showNewError()) { <small class="alert">{{ newError() }}</small> }

          <label for="rp-confirm">Confirm new password</label>
          <input id="rp-confirm" type="password" formControlName="confirm" autocomplete="new-password" />
          @if (mismatch()) { <small class="alert">The two passwords don't match.</small> }

          @if (error()) { <p class="alert" role="alert">{{ error() }}</p> }
          <small class="hint">You'll be signed out of all your devices.</small>
          <div class="actions">
            <button class="button" type="submit" [disabled]="pending()">{{ pending() ? 'Saving…' : 'Change password' }}</button>
          </div>
        </form>
      }
    </section>
  `,
})
export class ResetPasswordPageComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly service = inject(AuthService);
  private readonly auth = inject(AuthState);

  readonly policy = POLICY;
  readonly token = signal('');
  readonly pending = signal(false);
  readonly done = signal(false);
  readonly error = signal('');
  readonly linkProblem = signal('');
  readonly form = this.fb.nonNullable.group({
    newPassword: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72), Validators.pattern(/^(?=.*[A-Za-z])(?=.*\d).+$/)]],
    confirm: [''],
  });

  ngOnInit(): void {
    this.token.set(this.route.snapshot.queryParamMap.get('token')?.trim() ?? '');
  }

  showNewError(): boolean {
    const control = this.form.controls.newPassword;
    return control.invalid && (control.touched || control.dirty);
  }
  newError(): string {
    return serverFieldError(this.form.controls.newPassword, POLICY);
  }
  mismatch(): boolean {
    const { newPassword, confirm } = this.form.controls;
    return confirm.dirty && confirm.value !== newPassword.value;
  }

  submit(): void {
    clearApiFieldErrors(this.form);
    this.form.markAllAsTouched();
    this.form.controls.confirm.markAsDirty();
    const { newPassword, confirm } = this.form.getRawValue();
    if (this.form.invalid || newPassword !== confirm || this.pending()) return;
    this.pending.set(true);
    this.error.set('');
    this.service.resetPassword(this.token(), newPassword).subscribe({
      next: () => {
        this.pending.set(false);
        // every session was revoked on the server; do not leave a half-working one here
        this.auth.clear();
        this.done.set(true);
      },
      error: (e) => {
        this.pending.set(false);
        if (e?.code === 'INVALID_TOKEN') {
          this.linkProblem.set('This link is invalid, has expired, or was already used.');
          return;
        }
        const mapped = applyApiFieldErrors(this.form, e);
        this.error.set(mapped ? '' : apiErrorMessage(e, 'We could not change your password. Please try again.'));
      },
    });
  }
}
