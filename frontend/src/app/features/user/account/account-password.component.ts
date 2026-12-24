import { ChangeDetectionStrategy, Component, inject, input, output, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { apiErrorMessage, applyApiFieldErrors, clearApiFieldErrors, serverFieldError } from '../../../core/forms/api-field-errors';
import { ToastService } from '../../../core/services/toast.service';
import { UserProfile } from '../user.models';
import { UserService } from '../user.service';
import { ACCOUNT_FORM_STYLES } from './account-styles';

const POLICY = 'Use 8 to 72 characters with at least one letter and one number.';

/** Change the password; for a Google-only account this is "set a password" and needs no current one. */
@Component({
  selector: 'app-account-password',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: ACCOUNT_FORM_STYLES,
  template: `
    @if (!profile().hasPassword) {
      <p class="hint" role="note">
        You signed up with Google, so you don't have a password yet. Set one if you'd also like to sign in with your
        email address.
      </p>
    }
    <form [formGroup]="form" (ngSubmit)="save()" novalidate>
      @if (profile().hasPassword) {
        <label for="pw-current">Current password</label>
        <input id="pw-current" type="password" formControlName="currentPassword" autocomplete="current-password" />
        @if (showError('currentPassword')) { <small class="alert">{{ fieldError('currentPassword', 'Enter your current password.') }}</small> }
      }
      <label for="pw-new">{{ profile().hasPassword ? 'New password' : 'Password' }}</label>
      <input id="pw-new" type="password" formControlName="newPassword" autocomplete="new-password" />
      <small class="hint">{{ policy }}</small>
      @if (showError('newPassword')) { <small class="alert">{{ fieldError('newPassword', policy) }}</small> }

      <label for="pw-confirm">Confirm password</label>
      <input id="pw-confirm" type="password" formControlName="confirm" autocomplete="new-password" />
      @if (form.controls.confirm.dirty && form.controls.confirm.value !== form.controls.newPassword.value) {
        <small class="alert">The two passwords don't match.</small>
      }
      <small class="hint">You'll stay signed in here; your other devices will be signed out.</small>
      @if (error()) { <p class="alert" role="alert">{{ error() }}</p> }
      <div class="actions">
        <button class="button" type="submit" [disabled]="pending() || !form.dirty">
          {{ pending() ? 'Saving…' : profile().hasPassword ? 'Change password' : 'Set password' }}
        </button>
      </div>
    </form>
  `,
})
export class AccountPasswordComponent {
  private readonly fb = inject(FormBuilder);
  private readonly users = inject(UserService);
  private readonly toast = inject(ToastService);

  readonly policy = POLICY;
  readonly profile = input.required<UserProfile>();
  readonly changed = output<void>();
  readonly dirtyChange = output<boolean>();
  readonly pending = signal(false);
  readonly error = signal('');

  readonly form = this.fb.nonNullable.group({
    currentPassword: [''],
    newPassword: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72), Validators.pattern(/^(?=.*[A-Za-z])(?=.*\d).+$/)]],
    confirm: [''],
  });

  constructor() {
    this.form.valueChanges.subscribe(() => this.dirtyChange.emit(this.form.dirty));
  }

  showError(field: 'currentPassword' | 'newPassword'): boolean {
    const control = this.form.controls[field];
    return (control.invalid || !!control.errors) && (control.touched || control.dirty);
  }
  fieldError(field: 'currentPassword' | 'newPassword', fallback: string): string {
    return serverFieldError(this.form.controls[field], fallback);
  }

  save(): void {
    clearApiFieldErrors(this.form);
    this.form.markAllAsTouched();
    const { currentPassword, newPassword, confirm } = this.form.getRawValue();
    if (this.profile().hasPassword && !currentPassword) {
      this.form.controls.currentPassword.setErrors({ required: true });
      return;
    }
    if (this.form.controls.newPassword.invalid || newPassword !== confirm || this.pending()) {
      this.form.controls.confirm.markAsDirty();
      return;
    }
    this.pending.set(true);
    this.error.set('');
    this.users.changePassword(newPassword, this.profile().hasPassword ? currentPassword : undefined).subscribe({
      next: () => {
        this.pending.set(false);
        this.toast.show(this.profile().hasPassword ? 'Password changed.' : 'Password set.');
        this.form.reset({ currentPassword: '', newPassword: '', confirm: '' });
        this.form.markAsPristine();
        this.dirtyChange.emit(false);
        this.changed.emit(); // reloads the profile so a first password flips the account to "has a password"
      },
      error: (e) => {
        this.pending.set(false);
        const mapped = applyApiFieldErrors(this.form, e);
        this.error.set(mapped ? '' : apiErrorMessage(e, 'We could not change your password.'));
      },
    });
  }
}
