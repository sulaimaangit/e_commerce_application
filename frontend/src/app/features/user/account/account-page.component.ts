import { ChangeDetectionStrategy, Component, HostListener, OnInit, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, CanDeactivateFn, Router } from '@angular/router';
import { apiErrorMessage } from '../../../core/forms/api-field-errors';
import { ConfirmService } from '../../../core/services/confirm.service';
import { UserProfile } from '../user.models';
import { UserService } from '../user.service';
import { AccountAddressesComponent } from './account-addresses.component';
import { AccountDangerComponent } from './account-danger.component';
import { AccountEmailComponent } from './account-email.component';
import { AccountPasswordComponent } from './account-password.component';
import { AccountProfileComponent } from './account-profile.component';

export type AccountSection = 'profile' | 'email' | 'password' | 'addresses' | 'danger';
export const ACCOUNT_SECTIONS: { id: AccountSection; label: string }[] = [
  { id: 'profile', label: 'Profile' },
  { id: 'email', label: 'Email' },
  { id: 'password', label: 'Password' },
  { id: 'addresses', label: 'Addresses' },
  { id: 'danger', label: 'Danger zone' },
];

/** Leaving the account page with unsaved edits asks first. */
export const unsavedChangesGuard: CanDeactivateFn<{ hasUnsavedChanges(): boolean }> = (page) =>
  !page.hasUnsavedChanges() ||
  inject(ConfirmService).ask({
    title: 'Discard your changes?',
    message: 'You have edits that have not been saved.',
    confirmLabel: 'Discard changes',
    cancelLabel: 'Keep editing',
    danger: true,
  });

@Component({
  selector: 'app-account-page',
  imports: [
    AccountProfileComponent,
    AccountEmailComponent,
    AccountPasswordComponent,
    AccountAddressesComponent,
    AccountDangerComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="container account">
      <span class="eyebrow">Your account</span>
      <h1>Account settings</h1>
      <div class="tabs" role="tablist" aria-label="Account sections">
        @for (item of sections; track item.id) {
          <button
            type="button"
            role="tab"
            [class.active]="section() === item.id"
            [class.danger]="item.id === 'danger'"
            [attr.aria-selected]="section() === item.id"
            (click)="select(item.id)"
          >
            {{ item.label }}
          </button>
        }
      </div>

      @if (loading()) {
        <div class="skeleton" aria-busy="true" aria-label="Loading your account"></div>
      } @else if (error()) {
        <p class="error-text" role="alert">{{ error() }}</p>
        <button class="button button-secondary" type="button" (click)="load()">Try again</button>
      } @else if (profile(); as me) {
        <div class="panel surface" role="tabpanel">
          @switch (section()) {
            @case ('profile') { <app-account-profile [profile]="me" (saved)="profile.set($event)" (dirtyChange)="dirty.set($event)" /> }
            @case ('email') { <app-account-email [profile]="me" (changed)="load()" (dirtyChange)="dirty.set($event)" /> }
            @case ('password') { <app-account-password [profile]="me" (changed)="load()" (dirtyChange)="dirty.set($event)" /> }
            @case ('addresses') { <app-account-addresses (dirtyChange)="dirty.set($event)" /> }
            @case ('danger') { <app-account-danger [profile]="me" /> }
          }
        </div>
      }
    </section>
  `,
  styles: `
    .account { padding-block: 2.5rem; max-width: 52rem; }
    h1 { font-size: 2.4rem; letter-spacing: -0.05em; margin: 0.3rem 0 1rem; }
    .tabs { display: flex; gap: 0.3rem; overflow-x: auto; border-bottom: 1px solid var(--line); margin-bottom: 1.2rem; }
    .tabs button { background: none; border: 0; border-bottom: 3px solid transparent; padding: 0.65rem 0.9rem; font-weight: 700; color: var(--muted); cursor: pointer; white-space: nowrap; }
    .tabs button.active { color: var(--brand); border-bottom-color: var(--brand); }
    .tabs button.danger.active { color: var(--danger); border-bottom-color: var(--danger); }
    .panel { padding: 1.3rem; }
    .skeleton { height: 18rem; border-radius: var(--radius); background: linear-gradient(100deg, #e9ece6 20%, #f4f5f2 40%, #e9ece6 60%); background-size: 200% 100%; animation: shimmer 1.4s infinite; }
    @keyframes shimmer { to { background-position-x: -200%; } }
  `,
})
export class AccountPageComponent implements OnInit {
  private readonly users = inject(UserService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly confirm = inject(ConfirmService);

  readonly sections = ACCOUNT_SECTIONS;
  readonly profile = signal<UserProfile | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  /** True while any section holds edits that have not been saved. */
  readonly dirty = signal(false);
  readonly section = signal<AccountSection>('profile');

  ngOnInit(): void {
    this.route.queryParamMap.subscribe((params) => {
      const requested = params.get('section') as AccountSection | null;
      this.section.set(ACCOUNT_SECTIONS.some((s) => s.id === requested) ? requested! : 'profile');
      this.dirty.set(false);
    });
    this.load();
  }

  hasUnsavedChanges(): boolean {
    return this.dirty();
  }

  /** The browser's own "leave site?" prompt covers closing the tab or reloading. */
  @HostListener('window:beforeunload', ['$event'])
  onBeforeUnload(event: BeforeUnloadEvent): void {
    if (this.dirty()) event.preventDefault();
  }

  load(): void {
    this.loading.set(this.profile() === null);
    this.error.set('');
    this.users.profile().subscribe({
      next: (profile) => {
        this.profile.set(profile);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(apiErrorMessage(e, 'We could not load your account.'));
        this.loading.set(false);
      },
    });
  }

  async select(section: AccountSection): Promise<void> {
    if (section === this.section()) return;
    if (this.dirty()) {
      const leave = await this.confirm.ask({
        title: 'Discard your changes?',
        message: 'You have edits in this section that have not been saved.',
        confirmLabel: 'Discard changes',
        cancelLabel: 'Keep editing',
        danger: true,
      });
      if (!leave) return;
    }
    this.dirty.set(false);
    void this.router.navigate([], { relativeTo: this.route, queryParams: { section }, queryParamsHandling: 'merge' });
  }
}
