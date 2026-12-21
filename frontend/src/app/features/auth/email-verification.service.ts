import { Injectable, OnDestroy, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { apiErrorMessage } from '../../core/forms/api-field-errors';
import { AuthResult } from '../../core/models/api.models';
import { AuthState } from '../../core/services/auth-state.service';
import { ToastService } from '../../core/services/toast.service';
import { AuthService } from './auth.service';

/** Seconds the server makes a user wait between verification emails. */
export const RESEND_COOLDOWN_SECONDS = 60;

/**
 * Shared by the banner, the checkout page and the verification page: asks for another verification email, with a
 * cooldown that matches the server's one-per-minute limit, and re-reads the session after the address is verified.
 */
@Injectable({ providedIn: 'root' })
export class EmailVerification implements OnDestroy {
  private readonly auth = inject(AuthService);
  private readonly state = inject(AuthState);
  private readonly toast = inject(ToastService);
  private timer: ReturnType<typeof setInterval> | null = null;

  /** Seconds until another email may be requested; 0 when it can be requested now. */
  readonly cooldown = signal(0);
  readonly sending = signal(false);

  resend(): void {
    if (this.sending() || this.cooldown() > 0) return;
    this.sending.set(true);
    this.auth.resendVerification().subscribe({
      next: (result) => {
        this.sending.set(false);
        if (result.alreadyVerified) {
          this.toast.show('Your email address is already verified.');
          this.refreshSession().subscribe({ error: () => undefined });
          return;
        }
        this.toast.show('Verification email sent. Check your inbox.');
        this.startCooldown(result.cooldownSeconds || RESEND_COOLDOWN_SECONDS);
      },
      error: (error) => {
        this.sending.set(false);
        if (error?.status === 429) {
          // "...you can ask for another in 42 seconds." The server's message says how long.
          const wait = /(\d+)\s*seconds/.exec(String(error.message))?.[1];
          this.startCooldown(wait ? Number(wait) : RESEND_COOLDOWN_SECONDS);
        }
        this.toast.show(apiErrorMessage(error, 'We could not send the email. Please try again.'));
      },
    });
  }

  /**
   * Asks the server for a new access token, which carries the up-to-date "verified" flag. Used right after the user
   * clicked the link (possibly in another tab) and when ordering says the address is not verified yet.
   */
  refreshSession(): Observable<AuthResult> {
    return this.auth.refresh().pipe(tap((result) => this.state.setSession(result)));
  }

  startCooldown(seconds: number): void {
    this.stopTimer();
    this.cooldown.set(Math.max(0, Math.floor(seconds)));
    if (this.cooldown() === 0) return;
    this.timer = setInterval(() => {
      this.cooldown.update((value) => Math.max(0, value - 1));
      if (this.cooldown() === 0) this.stopTimer();
    }, 1000);
  }

  ngOnDestroy(): void {
    this.stopTimer();
  }

  private stopTimer(): void {
    if (this.timer !== null) clearInterval(this.timer);
    this.timer = null;
  }
}
