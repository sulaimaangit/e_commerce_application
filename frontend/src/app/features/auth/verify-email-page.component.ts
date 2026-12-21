import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthState } from '../../core/services/auth-state.service';
import { AUTH_CARD_STYLES } from './auth-card-styles';
import { AuthService } from './auth.service';
import { EmailVerification } from './email-verification.service';

type Phase = 'checking' | 'verified' | 'invalid';

/** Where the link in the verification email lands. Works signed in or out, in any browser. */
@Component({
  selector: 'app-verify-email-page',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: AUTH_CARD_STYLES,
  template: `
    <section class="card" aria-live="polite">
      <span class="eyebrow">Email verification</span>
      @switch (phase()) {
        @case ('checking') {
          <h1>Verifying your email…</h1>
          <p class="spinner" role="status">One moment.</p>
        }
        @case ('verified') {
          <h1>Your email is verified</h1>
          <p class="success" role="status">
            {{ email() ? email() + ' is confirmed.' : 'Thanks, your address is confirmed.' }} You can now place orders.
          </p>
          <div class="actions">
            <a class="button" routerLink="/catalog">Continue shopping</a>
            @if (!auth.isAuthenticated()) {
              <a class="button button-secondary" routerLink="/auth/login">Sign in</a>
            }
          </div>
        }
        @case ('invalid') {
          <h1>This link can't be used</h1>
          <p class="alert" role="alert">{{ message() }}</p>
          <p>Links work once and expire after 24 hours. You can ask for a new one.</p>
          <div class="actions">
            @if (auth.isAuthenticated()) {
              <button class="button" type="button" (click)="verification.resend()"
                [disabled]="verification.sending() || verification.cooldown() > 0">
                {{ verification.cooldown() > 0 ? 'Send again in ' + verification.cooldown() + 's' : 'Send me a new link' }}
              </button>
            } @else {
              <a class="button" routerLink="/auth/login" [queryParams]="{ returnUrl: '/user/account' }">Sign in to get a new link</a>
            }
          </div>
        }
      }
    </section>
  `,
})
export class VerifyEmailPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly service = inject(AuthService);
  readonly auth = inject(AuthState);
  readonly verification = inject(EmailVerification);

  readonly phase = signal<Phase>('checking');
  readonly email = signal('');
  readonly message = signal('This link is invalid or has expired.');

  ngOnInit(): void {
    const token = this.route.snapshot.queryParamMap.get('token')?.trim();
    if (!token) {
      this.phase.set('invalid');
      this.message.set('This link is incomplete. Open the link from your email again.');
      return;
    }
    this.service.verifyEmail(token).subscribe({
      next: (result) => {
        this.email.set(result.email);
        this.phase.set('verified');
        // If this browser is signed in, pick up the new "verified" flag so ordering works straight away.
        if (this.auth.isAuthenticated()) this.verification.refreshSession().subscribe({ error: () => undefined });
      },
      error: (error) => {
        this.message.set(
          error?.code === 'INVALID_TOKEN' || error?.status === 400
            ? 'This link is invalid, has expired, or was already used.'
            : (error?.message ?? 'We could not verify your email. Please try again.'),
        );
        this.phase.set('invalid');
      },
    });
  }
}
