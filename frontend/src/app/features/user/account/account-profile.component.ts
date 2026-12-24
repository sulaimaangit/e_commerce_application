import { ChangeDetectionStrategy, Component, effect, inject, input, output, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  apiErrorMessage,
  applyApiFieldErrors,
  clearApiFieldErrors,
  serverFieldError,
} from '../../../core/forms/api-field-errors';
import { AuthState } from '../../../core/services/auth-state.service';
import { ToastService } from '../../../core/services/toast.service';
import { UserProfile } from '../user.models';
import { UserService } from '../user.service';
import { ACCOUNT_FORM_STYLES } from './account-styles';

/** Name, phone and avatar. Email and role are deliberately not editable here. */
@Component({
  selector: 'app-account-profile',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: ACCOUNT_FORM_STYLES + `.avatar { display: flex; align-items: center; gap: 1rem; margin-bottom: 0.5rem; }
    .avatar img, .avatar .initial { width: 4rem; height: 4rem; border-radius: 50%; object-fit: cover; background: var(--brand); color: #fff; display: grid; place-items: center; font-size: 1.5rem; font-weight: 800; }
    dl { display: grid; gap: 0.3rem; margin: 0 0 1rem; font-size: 0.88rem; color: var(--muted); } dd { margin: 0; color: var(--ink); }`,
  template: `
    <div class="avatar">
      @if (form.controls.avatarUrl.value && avatarValid()) {
        <img [src]="form.controls.avatarUrl.value" alt="" width="64" height="64" referrerpolicy="no-referrer" />
      } @else {
        <span class="initial" aria-hidden="true">{{ initial() }}</span>
      }
      <dl>
        <div><dt class="sr-only">Email</dt><dd>{{ profile().email }}</dd></div>
        <div><dt class="sr-only">Sign-in</dt><dd>{{ profile().provider === 'GOOGLE' ? 'Signed in with Google' : 'Email and password' }}{{ profile().googleLinked && profile().provider === 'LOCAL' ? ' · Google linked' : '' }}</dd></div>
      </dl>
    </div>
    <form [formGroup]="form" (ngSubmit)="save()" novalidate>
      <label for="pf-name">Full name</label>
      <input id="pf-name" formControlName="name" maxlength="100" autocomplete="name" />
      @if (showError('name')) { <small class="alert">{{ fieldError('name', 'Enter your name (2 to 100 characters).') }}</small> }

      <label for="pf-phone">Mobile number</label>
      <input id="pf-phone" formControlName="phone" inputmode="tel" autocomplete="tel" placeholder="98765 43210" />
      <small class="hint">Indian mobile number, saved with the +91 prefix.</small>
      @if (showError('phone')) { <small class="alert">{{ fieldError('phone', 'Enter a 10-digit Indian mobile number.') }}</small> }

      <label for="pf-avatar">Profile picture link (optional)</label>
      <input id="pf-avatar" formControlName="avatarUrl" type="url" placeholder="https://…" autocomplete="off" />
      @if (showError('avatarUrl')) { <small class="alert">{{ fieldError('avatarUrl', 'Use a link that starts with https://') }}</small> }

      @if (error()) { <p class="alert" role="alert">{{ error() }}</p> }
      <div class="actions">
        <button class="button" type="submit" [disabled]="pending() || !form.dirty">{{ pending() ? 'Saving…' : 'Save changes' }}</button>
        @if (form.dirty) { <button class="button button-secondary" type="button" (click)="reset()">Discard</button> }
      </div>
    </form>
  `,
})
export class AccountProfileComponent {
  private readonly fb = inject(FormBuilder);
  private readonly users = inject(UserService);
  private readonly auth = inject(AuthState);
  private readonly toast = inject(ToastService);

  readonly profile = input.required<UserProfile>();
  readonly saved = output<UserProfile>();
  readonly dirtyChange = output<boolean>();
  readonly pending = signal(false);
  readonly error = signal('');

  readonly form = this.fb.group({
    name: this.fb.nonNullable.control('', [Validators.required, Validators.minLength(2), Validators.maxLength(100)]),
    phone: this.fb.nonNullable.control('', Validators.maxLength(30)),
    avatarUrl: this.fb.nonNullable.control('', [Validators.maxLength(1000), Validators.pattern(/^(https:\/\/\S+)?$/i)]),
  });

  constructor() {
    effect(() => this.load(this.profile()));
    this.form.statusChanges.subscribe(() => this.dirtyChange.emit(this.form.dirty));
    this.form.valueChanges.subscribe(() => this.dirtyChange.emit(this.form.dirty));
  }

  initial(): string {
    return (this.profile().name.trim()[0] ?? '?').toUpperCase();
  }
  avatarValid(): boolean {
    return this.form.controls.avatarUrl.valid;
  }
  showError(field: 'name' | 'phone' | 'avatarUrl'): boolean {
    const control = this.form.controls[field];
    return control.invalid && (control.touched || control.dirty);
  }
  fieldError(field: 'name' | 'phone' | 'avatarUrl', fallback: string): string {
    return serverFieldError(this.form.controls[field], fallback);
  }

  reset(): void {
    this.load(this.profile());
    this.error.set('');
  }

  save(): void {
    clearApiFieldErrors(this.form); // a server-side error must not block the retry
    this.form.markAllAsTouched();
    if (this.form.invalid || this.pending()) return;
    this.pending.set(true);
    this.error.set('');
    const value = this.form.getRawValue();
    this.users
      .updateProfile({
        name: value.name.trim(),
        phone: value.phone.trim() || null,
        avatarUrl: value.avatarUrl.trim() || null,
        version: this.profile().version,
      })
      .subscribe({
        next: (profile) => {
          this.pending.set(false);
          this.auth.updateProfile({ name: profile.name }); // the header changes now, no reload
          this.toast.show('Profile saved.');
          this.saved.emit(profile);
        },
        error: (e) => {
          this.pending.set(false);
          const mapped = applyApiFieldErrors(this.form, e);
          this.error.set(mapped ? '' : apiErrorMessage(e, 'We could not save your profile.'));
        },
      });
  }

  private load(profile: UserProfile): void {
    this.form.reset(
      { name: profile.name, phone: profile.phone ?? '', avatarUrl: profile.avatarUrl ?? '' },
      { emitEvent: false },
    );
    this.form.markAsPristine();
    this.dirtyChange.emit(false);
  }
}
