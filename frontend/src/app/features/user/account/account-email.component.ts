import { ChangeDetectionStrategy, Component, inject, input, output, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { apiErrorMessage, applyApiFieldErrors, clearApiFieldErrors, serverFieldError } from '../../../core/forms/api-field-errors';
import { emailErrorMessage, emailValidator, normaliseEmail } from '../../../core/forms/email.validator';
import { ToastService } from '../../../core/services/toast.service';
import { EmailVerification } from '../../auth/email-verification.service';
import { UserProfile } from '../user.models';
import { UserService } from '../user.service';
import { ACCOUNT_FORM_STYLES } from './account-styles';

/**
 * Switching the sign-in email. A confirmation link goes to the new address and the account keeps its current email
 * until it is clicked. Not offered to Google-only accounts, which have no password to confirm with.
 */
@Component({
  selector: 'app-account-email',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: ACCOUNT_FORM_STYLES + `.badge { display: inline-block; font-size: 0.75rem; font-weight: 800; border-radius: 999px; padding: 0.1rem 0.6rem; margin-left: 0.4rem; }
    .badge.ok { background: var(--brand-tint); color: var(--brand); } .badge.warn { background: #fff0cf; color: #6a4a00; }
    .sent { background: var(--brand-tint); color: var(--brand); border-radius: 0.6rem; padding: 0.8rem 1rem; font-weight: 600; max-width: 34rem; }`,
  template: `
    <p>
      Your email address is <strong>{{ profile().email }}</strong>
      @if (profile().emailVerified) {
        <span class="badge ok">Verified</span>
      } @else {
        <span class="badge warn">Not verified</span>
      }
    </p>
    @if (!profile().emailVerified) {
      <p class="hint">
        Verify your email to place orders. We sent a link when you signed up.
        <button class="button button-secondary" type="button" (click)="verification.resend()"
          [disabled]="verification.sending() || verification.cooldown() > 0">
          {{ verification.cooldown() > 0 ? 'Resend in ' + verification.cooldown() + 's' : 'Resend verification email' }}
        </button>
      </p>
    }
    @if (!profile().hasPassword) {
      <p class="hint" role="note">
        This account signs in with Google, so its email address can't be changed here. It follows your Google
        account.
      </p>
    } @else {
      @if (sentTo()) {
        <p class="sent" role="status">
          We sent a confirmation link to <strong>{{ sentTo() }}</strong>. Your email stays
          <strong>{{ profile().email }}</strong> until you click it.
        </p>
      }
      <form [formGroup]="form" (ngSubmit)="save()" novalidate>
        <label for="em-new">New email address</label>
        <input id="em-new" type="email" formControlName="newEmail" autocomplete="email" inputmode="email" />
        @if (showError('newEmail')) { <small class="alert">{{ newEmailError() }}</small> }

        <label for="em-pw">Current password</label>
        <input id="em-pw" type="password" formControlName="currentPassword" autocomplete="current-password" />
        @if (showError('currentPassword')) { <small class="alert">{{ fieldError('currentPassword', 'Enter your current password.') }}</small> }

        <small class="hint">
          We'll email a confirmation link to the new address, and tell your current address about the request. When you
          click the link you'll be signed out everywhere and sign in with the new address. Orders you've already placed
          stay linked to the address you used at the time.
        </small>
        @if (error()) { <p class="alert" role="alert">{{ error() }}</p> }
        <div class="actions">
          <button class="button" type="submit" [disabled]="pending() || !form.dirty">{{ pending() ? 'Sending…' : 'Send confirmation link' }}</button>
        </div>
      </form>
    }
  `,
})
export class AccountEmailComponent {
  private readonly fb = inject(FormBuilder);
  private readonly users = inject(UserService);
  private readonly toast = inject(ToastService);
  readonly verification = inject(EmailVerification);

  readonly profile = input.required<UserProfile>();
  /** Kept for the account page; the email itself only changes later, from the link. */
  readonly changed = output<void>();
  readonly dirtyChange = output<boolean>();
  readonly pending = signal(false);
  readonly error = signal('');
  readonly sentTo = signal('');

  readonly form = this.fb.nonNullable.group({
    newEmail: ['', [Validators.required, emailValidator()]],
    currentPassword: ['', Validators.required],
  });

  constructor() {
    this.form.valueChanges.subscribe(() => this.dirtyChange.emit(this.form.dirty));
  }

  showError(field: 'newEmail' | 'currentPassword'): boolean {
    const control = this.form.controls[field];
    return control.invalid && (control.touched || control.dirty);
  }
  newEmailError(): string {
    return emailErrorMessage(this.form.controls.newEmail);
  }
  fieldError(field: 'currentPassword', fallback: string): string {
    return serverFieldError(this.form.controls[field], fallback);
  }

  save(): void {
    clearApiFieldErrors(this.form);
    this.form.markAllAsTouched();
    if (this.form.invalid || this.pending()) return;
    this.pending.set(true);
    this.error.set('');
    const { newEmail, currentPassword } = this.form.getRawValue();
    const address = normaliseEmail(newEmail);
    this.users.changeEmail(address, currentPassword).subscribe({
      next: () => {
        this.pending.set(false);
        this.sentTo.set(address);
        this.form.reset({ newEmail: '', currentPassword: '' });
        this.form.markAsPristine();
        this.dirtyChange.emit(false);
        this.toast.show('Confirmation link sent. Check the new inbox.');
        this.changed.emit();
      },
      error: (e) => {
        this.pending.set(false);
        const mapped = applyApiFieldErrors(this.form, e);
        this.error.set(mapped ? '' : apiErrorMessage(e, 'We could not start the email change.'));
      },
    });
  }
}
