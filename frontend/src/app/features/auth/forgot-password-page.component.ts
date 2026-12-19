import { ChangeDetectionStrategy, Component } from '@angular/core';

@Component({
  selector: 'app-forgot-password-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container pending">
    <span class="eyebrow">Account help</span>
    <h1>Password reset isn’t available yet</h1>
    <p>
      // TODO(phase-2): auth-service has no password-reset endpoint. Contact support or return to
      sign in.
    </p>
    <a class="button" href="/auth/login">Back to sign in</a>
  </section>`,
  styles: [
    `
      .pending {
        padding-block: 5rem;
        max-width: 48rem;
      }
      .pending h1 {
        font-size: clamp(2rem, 7vw, 3rem);
        letter-spacing: -0.05em;
      }
      .pending p {
        color: var(--muted);
        line-height: 1.7;
      }
    `,
  ],
})
export class ForgotPasswordPageComponent {}
