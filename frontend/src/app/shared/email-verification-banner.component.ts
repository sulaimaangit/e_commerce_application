import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { AuthState } from '../core/services/auth-state.service';
import { ToastService } from '../core/services/toast.service';
import { EmailVerification } from '../features/auth/email-verification.service';

const DISMISSED_KEY = 'rigforge.verifyBannerDismissed';

/**
 * Shown to a signed-in user whose email is not verified yet. They can browse and fill a cart; ordering needs the
 * verified address. Dismissible for the rest of the browser session.
 */
@Component({
  selector: 'app-email-verification-banner',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    .banner { background: #fff6dd; border-bottom: 1px solid #ecd9a0; color: #4a3b0a; }
    .row { display: flex; align-items: center; gap: 0.8rem 1rem; flex-wrap: wrap; padding-block: 0.6rem; font-size: 0.9rem; }
    .message { flex: 1 1 18rem; }
    button { font: inherit; font-weight: 700; cursor: pointer; border-radius: 0.5rem; padding: 0.35rem 0.8rem; border: 1px solid #b89a3a; background: #fff; color: inherit; }
    button:disabled { opacity: 0.6; cursor: not-allowed; }
    .link { border: 0; background: none; text-decoration: underline; padding: 0.35rem 0.2rem; }
    .close { border: 0; background: none; font-size: 1.3rem; line-height: 1; padding: 0.1rem 0.5rem; }
  `,
  template: `
    @if (visible()) {
      <div class="banner" role="region" aria-label="Email verification">
        <div class="container row">
          <span class="message">
            <strong>Verify your email to place orders.</strong>
            We sent a link to {{ auth.user()?.email }}.
          </span>
          <button type="button" (click)="verification.resend()" [disabled]="verification.sending() || verification.cooldown() > 0">
            {{ verification.cooldown() > 0 ? 'Resend in ' + verification.cooldown() + 's' : 'Resend email' }}
          </button>
          <button class="link" type="button" (click)="check()" [disabled]="checking()">I've verified it</button>
          <button class="close" type="button" (click)="dismiss()" aria-label="Dismiss this message">×</button>
        </div>
      </div>
    }
  `,
})
export class EmailVerificationBannerComponent {
  readonly auth = inject(AuthState);
  readonly verification = inject(EmailVerification);
  private readonly toast = inject(ToastService);

  private readonly dismissed = signal(this.readDismissed());
  readonly checking = signal(false);
  readonly visible = computed(() => this.auth.isAuthenticated() && !this.auth.isEmailVerified() && !this.dismissed());

  dismiss(): void {
    this.dismissed.set(true);
    try {
      sessionStorage.setItem(DISMISSED_KEY, '1');
    } catch {
      /* storage can be unavailable (private mode); the banner just returns on reload */
    }
  }

  /** The user clicked the link, perhaps in another tab: ask the server for a token that says so. */
  check(): void {
    this.checking.set(true);
    this.verification.refreshSession().subscribe({
      next: () => {
        this.checking.set(false);
        this.toast.show(this.auth.isEmailVerified() ? 'Thanks, your email is verified.' : 'Not verified yet. Open the link in the email we sent.');
      },
      error: () => {
        this.checking.set(false);
        this.toast.show('We could not check right now. Please try again.');
      },
    });
  }

  private readDismissed(): boolean {
    try {
      return sessionStorage.getItem(DISMISSED_KEY) === '1';
    } catch {
      return false;
    }
  }
}
