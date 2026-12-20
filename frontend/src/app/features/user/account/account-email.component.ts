import { ChangeDetectionStrategy, Component, inject, input, output, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { apiErrorMessage, applyApiFieldErrors, clearApiFieldErrors, serverFieldError } from '../../../core/forms/api-field-errors';
import { AuthState } from '../../../core/services/auth-state.service';
import { ToastService } from '../../../core/services/toast.service';
import { UserProfile } from '../user.models';
import { UserService } from '../user.service';
import { ACCOUNT_FORM_STYLES } from './account-styles';

/** Switching the sign-in email. Not offered to Google-only accounts, which have no password to confirm with. */
@Component({
  selector: 'app-account-email',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: ACCOUNT_FORM_STYLES,
  template: `
    <p>Your email address is <strong>{{ profile().email }}</strong>.</p>
    @if (!profile().hasPassword) {
      <p class="hint" role="note">
        This account signs in with Google, so its email address can't be changed here. It follows your Google
        account.
      </p>
    } @else {
      <form [formGroup]="form" (ngSubmit)="save()" novalidate>
        <label for="em-new">New email address</label>
        <input id="em-new" type="email" formControlName="newEmail" autocomplete="email" inputmode="email" />
        @if (showError('newEmail')) { <small class="alert">{{ fieldError('newEmail', 'Enter a valid email address.') }}</small> }

        <label for="em-pw">Current password</label>
        <input id="em-pw" type="password" formControlName="currentPassword" autocomplete="current-password" />
        @if (showError('currentPassword')) { <small class="alert">{{ fieldError('currentPassword', 'Enter your current password.') }}</small> }

        <small class="hint">
          You'll sign in with the new address from now on and be signed out on your other devices. Orders you've
          already placed stay linked to the address you used at the time.
        </small>
        @if (error()) { <p class="alert" role="alert">{{ error() }}</p> }
        <div class="actions">
          <button class="button" type="submit" [disabled]="pending() || !form.dirty">{{ pending() ? 'Saving…' : 'Change email' }}</button>
        </div>
      </form>
    }
  `,
})
export class AccountEmailComponent {
  private readonly fb = inject(FormBuilder);
  private readonly users = inject(UserService);
  private readonly auth = inject(AuthState);
  private readonly toast = inject(ToastService);

  readonly profile = input.required<UserProfile>();
  readonly changed = output<void>();
  readonly dirtyChange = output<boolean>();
  readonly pending = signal(false);
  readonly error = signal('');

  readonly form = this.fb.nonNullable.group({
    newEmail: ['', [Validators.required, Validators.email, Validators.maxLength(255)]],
    currentPassword: ['', Validators.required],
  });

  constructor() {
    this.form.valueChanges.subscribe(() => this.dirtyChange.emit(this.form.dirty));
  }

  showError(field: 'newEmail' | 'currentPassword'): boolean {
    const control = this.form.controls[field];
    return control.invalid && (control.touched || control.dirty);
  }
  fieldError(field: 'newEmail' | 'currentPassword', fallback: string): string {
    return serverFieldError(this.form.controls[field], fallback);
  }

  save(): void {
    clearApiFieldErrors(this.form);
    this.form.markAllAsTouched();
    if (this.form.invalid || this.pending()) return;
    this.pending.set(true);
    this.error.set('');
    const { newEmail, currentPassword } = this.form.getRawValue();
    this.users.changeEmail(newEmail.trim(), currentPassword).subscribe({
      next: (result) => {
        this.pending.set(false);
        this.auth.setSession(result); // the fresh token already names the new address
        this.form.reset({ newEmail: '', currentPassword: '' });
        this.form.markAsPristine();
        this.dirtyChange.emit(false);
        this.toast.show('Email address changed');
        this.changed.emit();
      },
      error: (e) => {
        this.pending.set(false);
        const mapped = applyApiFieldErrors(this.form, e);
        this.error.set(mapped ? '' : apiErrorMessage(e, 'We could not change your email address.'));
      },
    });
  }
}
