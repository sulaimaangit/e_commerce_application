import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { apiErrorMessage, applyApiFieldErrors, clearApiFieldErrors, serverFieldError } from '../../../core/forms/api-field-errors';
import { AuthState } from '../../../core/services/auth-state.service';
import { ConfirmService } from '../../../core/services/confirm.service';
import { ToastService } from '../../../core/services/toast.service';
import { UserProfile } from '../user.models';
import { UserService } from '../user.service';
import { ACCOUNT_FORM_STYLES } from './account-styles';

/** Deactivating the account. It is a soft delete: orders and payments stay, and an administrator can restore it. */
@Component({
  selector: 'app-account-danger',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: ACCOUNT_FORM_STYLES + `.zone { border: 1px solid var(--danger); border-radius: var(--radius); padding: 1.1rem; } h3 { margin: 0 0 0.4rem; color: var(--danger); } .danger { background: var(--danger); }`,
  template: `
    <div class="zone">
      <h3>Deactivate account</h3>
      <p>
        You'll be signed out everywhere and won't be able to sign in. Your orders and payment records are kept for
        our records. Contact us if you change your mind and we can restore it.
      </p>
      <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
        @if (profile().hasPassword) {
          <label for="da-pw">Enter your password to confirm</label>
          <input id="da-pw" type="password" formControlName="password" autocomplete="current-password" />
          @if (fieldError('password')) { <small class="alert">{{ fieldError('password') }}</small> }
        } @else {
          <label for="da-email">Type your email address ({{ profile().email }}) to confirm</label>
          <input id="da-email" type="email" formControlName="confirmEmail" autocomplete="off" />
          @if (fieldError('confirmEmail')) { <small class="alert">{{ fieldError('confirmEmail') }}</small> }
        }
        @if (error()) { <p class="alert" role="alert">{{ error() }}</p> }
        <div class="actions">
          <button class="button danger" type="submit" [disabled]="pending() || !ready()">
            {{ pending() ? 'Deactivating…' : 'Deactivate my account' }}
          </button>
        </div>
      </form>
    </div>
  `,
})
export class AccountDangerComponent {
  private readonly fb = inject(FormBuilder);
  private readonly users = inject(UserService);
  private readonly auth = inject(AuthState);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);

  readonly profile = input.required<UserProfile>();
  readonly pending = signal(false);
  readonly error = signal('');
  readonly form = this.fb.nonNullable.group({ password: [''], confirmEmail: [''] });

  ready(): boolean {
    const { password, confirmEmail } = this.form.getRawValue();
    return this.profile().hasPassword ? password.length > 0 : confirmEmail.trim().length > 0;
  }
  fieldError(field: 'password' | 'confirmEmail'): string {
    return serverFieldError(this.form.controls[field], '');
  }

  async submit(): Promise<void> {
    if (!this.ready() || this.pending()) return;
    const sure = await this.confirm.ask({
      title: 'Deactivate your account?',
      message: 'You will be signed out on every device and will not be able to sign in again.',
      confirmLabel: 'Yes, deactivate',
      cancelLabel: 'Keep my account',
      danger: true,
    });
    if (!sure) return;
    clearApiFieldErrors(this.form);
    this.pending.set(true);
    this.error.set('');
    const { password, confirmEmail } = this.form.getRawValue();
    this.users
      .deactivate(this.profile().hasPassword ? { password } : { confirmEmail: confirmEmail.trim() })
      .subscribe({
        next: () => {
          this.pending.set(false);
          this.auth.clear();
          this.toast.show('Your account has been deactivated');
          void this.router.navigateByUrl('/');
        },
        error: (e) => {
          this.pending.set(false);
          const mapped = applyApiFieldErrors(this.form, e);
          this.error.set(mapped ? '' : apiErrorMessage(e, 'We could not deactivate your account.'));
        },
      });
  }
}
