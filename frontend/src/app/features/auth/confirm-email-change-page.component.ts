import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthState } from '../../core/services/auth-state.service';
import { AUTH_CARD_STYLES } from './auth-card-styles';
import { AuthService } from './auth.service';

type Phase = 'checking' | 'changed' | 'invalid';

/** Where the link sent to a NEW email address lands. Only now does the account switch to it. */
@Component({
  selector: 'app-confirm-email-change-page',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: AUTH_CARD_STYLES,
  template: `
    <section class="card" aria-live="polite">
      <span class="eyebrow">Email change</span>
      @switch (phase()) {
        @case ('checking') {
          <h1>Confirming your new email…</h1>
          <p class="spinner" role="status">One moment.</p>
        }
        @case ('changed') {
          <h1>Your email address has been changed</h1>
          <p class="success" role="status">
            Your sign-in email is now <strong>{{ email() }}</strong>. For your security, you've been signed out everywhere. Sign in again with your new address.
          </p>
          <div class="actions"><a class="button" routerLink="/auth/login">Sign in</a></div>
        }
        @case ('invalid') {
          <h1>This link can't be used</h1>
          <p class="alert" role="alert">{{ message() }}</p>
          <p>Confirmation links work once and expire after 24 hours. Your email has not changed.</p>
          <div class="actions"><a class="button" routerLink="/user/account" [queryParams]="{ section: 'email' }">Back to my account</a></div>
        }
      }
    </section>
  `,
})
export class ConfirmEmailChangePageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly service = inject(AuthService);
  private readonly auth = inject(AuthState);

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
    this.service.confirmEmailChange(token).subscribe({
      next: (result) => {
        this.email.set(result.email);
        this.auth.clear(); // the server ended every session, and the old tokens carry the old address
        this.phase.set('changed');
      },
      error: (error) => {
        this.message.set(
          error?.status === 409
            ? 'That email address is now in use by another account, so it could not be applied.'
            : error?.code === 'INVALID_TOKEN'
              ? 'This link is invalid, has expired, or was already used.'
              : (error?.message ?? 'We could not confirm the change. Please try again.'),
        );
        this.phase.set('invalid');
      },
    });
  }
}
