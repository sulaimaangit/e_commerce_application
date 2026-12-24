import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { apiErrorMessage, applyApiFieldErrors, clearApiFieldErrors, serverFieldError } from '../../core/forms/api-field-errors';
import { AuthState } from '../../core/services/auth-state.service';
import { ConfirmService } from '../../core/services/confirm.service';
import { ToastService } from '../../core/services/toast.service';
import { BadgeComponent } from '../../shared/badge.component';
import { AdminUserDetail } from '../user/user.models';
import { UserService } from '../user/user.service';
import { IST, IST_DATE_TIME } from './admin-labels';

const ACTION_LABEL: Record<string, string> = {
  PROFILE_UPDATED: 'Profile updated by the user',
  EMAIL_CHANGED: 'Email changed by the user',
  PASSWORD_CHANGED: 'Password changed by the user',
  PASSWORD_SET: 'Password set by the user',
  SELF_DEACTIVATED: 'Deactivated by the user',
  ADMIN_PROFILE_UPDATED: 'Profile corrected by an administrator',
  ADMIN_DEACTIVATED: 'Deactivated by an administrator',
  ADMIN_ACTIVATED: 'Reactivated by an administrator',
};

/** One account as an administrator sees it: correct a name or phone, switch it on or off, read the audit trail. */
@Component({
  selector: 'app-admin-user-detail-page',
  imports: [ReactiveFormsModule, RouterLink, DatePipe, BadgeComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="container page">
      <a class="back" routerLink="/admin/users">← Users</a>
      @if (loading() && !detail()) {
        <div class="skeleton" aria-busy="true" aria-label="Loading user"></div>
      } @else if (error() && !detail()) {
        <p class="error-text" role="alert">{{ error() }}</p>
        <button class="button button-secondary" type="button" (click)="load()">Try again</button>
      } @else if (detail(); as d) {
        <header class="top">
          <div>
            <h1>{{ d.profile.name }}</h1>
            <p class="meta">
              {{ d.profile.email }} ·
              <app-badge [tone]="d.status === 'ACTIVE' ? 'success' : 'danger'">{{ d.status === 'ACTIVE' ? 'Active' : 'Deactivated' }}</app-badge>
              <app-badge [tone]="d.profile.role === 'ROLE_ADMIN' ? 'info' : 'neutral'">{{ d.profile.role === 'ROLE_ADMIN' ? 'Administrator' : 'Customer' }}</app-badge>
            </p>
          </div>
          <div class="actions">
            @if (isSelf()) {
              <span class="hint">This is your own account.</span>
            } @else if (d.status === 'ACTIVE') {
              <button class="button button-secondary danger" type="button" [disabled]="busy()" (click)="toggle(true)">Deactivate</button>
            } @else {
              <button class="button" type="button" [disabled]="busy()" (click)="toggle(false)">Reactivate</button>
            }
          </div>
        </header>
        @if (actionError()) { <p class="error-text" role="alert">{{ actionError() }}</p> }

        <div class="grid">
          <section class="surface card" aria-labelledby="ud-profile">
            <h2 id="ud-profile">Profile</h2>
            <dl>
              <div><dt>Sign-in</dt><dd>{{ d.profile.provider === 'GOOGLE' ? 'Google' : 'Email and password' }}{{ d.profile.googleLinked && d.profile.provider === 'LOCAL' ? ' + Google' : '' }}</dd></div>
              <div><dt>Joined</dt><dd>{{ d.profile.createdAt | date: dateTime : ist }} IST</dd></div>
              <div><dt>Last sign-in</dt><dd>{{ d.profile.lastLoginAt ? (d.profile.lastLoginAt | date: dateTime : ist) + ' IST' : 'Never' }}</dd></div>
            </dl>
            <form [formGroup]="form" (ngSubmit)="save()" novalidate>
              <label for="ud-name">Name</label>
              <input id="ud-name" formControlName="name" maxlength="100" />
              @if (showError('name')) { <small class="alert">{{ fieldError('name', 'Enter a name (2 to 100 characters).') }}</small> }
              <label for="ud-phone">Mobile number</label>
              <input id="ud-phone" formControlName="phone" inputmode="tel" />
              @if (showError('phone')) { <small class="alert">{{ fieldError('phone', 'Enter a 10-digit Indian mobile number.') }}</small> }
              <small class="hint">Roles, email addresses and passwords can't be changed from here.</small>
              @if (formError()) { <p class="alert" role="alert">{{ formError() }}</p> }
              <button class="button" type="submit" [disabled]="busy() || !form.dirty">Save changes</button>
            </form>
          </section>

          <section class="surface card" aria-labelledby="ud-addr">
            <h2 id="ud-addr">Saved addresses ({{ d.addresses.length }})</h2>
            @for (a of d.addresses; track a.id) {
              <address>
                <strong>{{ a.label }}</strong>@if (a.isDefault) { <span class="tag">Default</span> }<br />
                {{ a.recipientName }}, {{ a.line1 }}@if (a.line2) { , {{ a.line2 }} }<br />
                {{ a.city }}, {{ a.state }} {{ a.pincode }} · {{ a.phone }}
              </address>
            } @empty {
              <p class="hint">No saved addresses.</p>
            }
          </section>
        </div>

        <section class="surface card" aria-labelledby="ud-audit">
          <h2 id="ud-audit">Audit trail</h2>
          <ul class="audit">
            @for (entry of d.audit; track $index) {
              <li>
                <strong>{{ label(entry.action) }}</strong>
                <span>{{ entry.at | date: dateTime : ist }} IST · by {{ entry.actorEmail }}</span>
                @if (entry.details) { <small>{{ entry.details }}</small> }
              </li>
            } @empty {
              <li class="hint">Nothing recorded yet.</li>
            }
          </ul>
        </section>
      }
    </section>
  `,
  styles: `
    .page { padding-block: 2.5rem; max-width: 64rem; }
    .back { display: inline-block; color: var(--brand); font-weight: 700; text-decoration: none; margin-bottom: 1rem; }
    .top { display: flex; justify-content: space-between; align-items: flex-start; flex-wrap: wrap; gap: 1rem; margin-bottom: 1rem; }
    h1 { font-size: 2.2rem; letter-spacing: -0.05em; margin: 0.2rem 0; }
    .meta { color: var(--muted); margin: 0; display: flex; gap: 0.5rem; align-items: center; flex-wrap: wrap; }
    .danger { color: var(--danger); border-color: var(--danger); }
    .grid { display: grid; gap: 1rem; margin-bottom: 1rem; }
    .card { padding: 1.1rem; margin-bottom: 1rem; } .grid .card { margin-bottom: 0; }
    .card h2 { font-size: 0.8rem; letter-spacing: 0.1em; text-transform: uppercase; color: var(--muted); margin: 0 0 0.7rem; }
    dl { margin: 0 0 1rem; display: grid; gap: 0.4rem; font-size: 0.88rem; } dl > div { display: flex; justify-content: space-between; gap: 1rem; }
    dt { color: var(--muted); } dd { margin: 0; text-align: right; }
    form { display: grid; gap: 0.35rem; } label { font-weight: 700; font-size: 0.82rem; margin-top: 0.4rem; }
    input { min-height: 2.6rem; border: 1px solid var(--line); border-radius: 0.55rem; padding: 0.4rem 0.65rem; }
    form .button { justify-self: start; margin-top: 0.6rem; }
    .alert { color: var(--danger); font-size: 0.88rem; } .hint { color: var(--muted); font-size: 0.85rem; }
    address { font-style: normal; line-height: 1.5; padding: 0.5rem 0; border-bottom: 1px solid var(--line); }
    .tag { font-size: 0.7rem; font-weight: 800; color: var(--brand); background: var(--brand-tint); border-radius: 999px; padding: 0.1rem 0.5rem; margin-left: 0.4rem; }
    .audit { list-style: none; margin: 0; padding: 0; display: grid; gap: 0.8rem; }
    .audit li { display: grid; gap: 0.1rem; } .audit span, .audit small { color: var(--muted); font-size: 0.82rem; }
    .skeleton { height: 18rem; border-radius: var(--radius); background: linear-gradient(100deg, #e8ebf3 20%, #f3f5fa 40%, #e8ebf3 60%); background-size: 200% 100%; animation: shimmer 1.4s infinite; }
    @media (min-width: 800px) { .grid { grid-template-columns: 1.1fr 1fr; } }
    @keyframes shimmer { to { background-position-x: -200%; } }
  `,
})
export class AdminUserDetailPageComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly users = inject(UserService);
  private readonly route = inject(ActivatedRoute);
  private readonly auth = inject(AuthState);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);

  readonly userId = Number(this.route.snapshot.paramMap.get('id'));
  readonly ist = IST;
  readonly dateTime = IST_DATE_TIME;
  readonly detail = signal<AdminUserDetail | null>(null);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly actionError = signal('');
  readonly formError = signal('');

  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(100)]],
    phone: ['', Validators.maxLength(30)],
  });

  ngOnInit(): void {
    this.load();
  }

  isSelf(): boolean {
    return this.auth.user()?.id === this.userId;
  }
  label(action: string): string {
    return ACTION_LABEL[action] ?? action;
  }
  showError(field: 'name' | 'phone'): boolean {
    const control = this.form.controls[field];
    return control.invalid && (control.touched || control.dirty);
  }
  fieldError(field: 'name' | 'phone', fallback: string): string {
    return serverFieldError(this.form.controls[field], fallback);
  }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.users.adminUser(this.userId).subscribe({
      next: (detail) => this.show(detail),
      error: (e) => {
        this.error.set(apiErrorMessage(e, 'Could not load this user.'));
        this.loading.set(false);
      },
    });
  }

  save(): void {
    this.form.markAllAsTouched();
    const current = this.detail();
    if (!current || this.form.invalid || this.busy()) return;
    clearApiFieldErrors(this.form);
    this.busy.set(true);
    this.formError.set('');
    const { name, phone } = this.form.getRawValue();
    this.users.adminUpdate(this.userId, { name: name.trim(), phone: phone.trim() || null, version: current.profile.version }).subscribe({
      next: (detail) => {
        this.busy.set(false);
        this.toast.show('User updated.');
        this.show(detail);
      },
      error: (e) => {
        this.busy.set(false);
        const mapped = applyApiFieldErrors(this.form, e);
        this.formError.set(mapped ? '' : apiErrorMessage(e, 'We could not save the changes.'));
      },
    });
  }

  async toggle(deactivate: boolean): Promise<void> {
    const d = this.detail();
    if (!d || this.busy()) return;
    const sure = await this.confirm.ask(
      deactivate
        ? {
            title: `Deactivate ${d.profile.name}?`,
            message: 'They will be signed out everywhere and will not be able to sign in until you reactivate the account. Their orders are kept.',
            confirmLabel: 'Deactivate',
            danger: true,
          }
        : {
            title: `Reactivate ${d.profile.name}?`,
            message: 'They will be able to sign in again.',
            confirmLabel: 'Reactivate',
          },
    );
    if (!sure) return;
    this.busy.set(true);
    this.actionError.set('');
    (deactivate ? this.users.deactivateUser(this.userId) : this.users.activate(this.userId)).subscribe({
      next: () => {
        this.busy.set(false);
        this.toast.show(deactivate ? 'Account deactivated.' : 'Account reactivated.');
        this.load();
      },
      error: (e) => {
        this.busy.set(false);
        this.actionError.set(apiErrorMessage(e, 'That change could not be made.'));
      },
    });
  }

  private show(detail: AdminUserDetail): void {
    this.detail.set(detail);
    this.form.reset({ name: detail.profile.name, phone: detail.profile.phone ?? '' });
    this.form.markAsPristine();
    this.loading.set(false);
  }
}
