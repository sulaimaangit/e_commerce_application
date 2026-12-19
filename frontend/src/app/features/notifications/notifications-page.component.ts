import { ChangeDetectionStrategy, Component } from '@angular/core';
@Component({
  selector: 'app-notifications-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page">
    <span class="eyebrow">Your account</span>
    <h1>Notifications</h1>
    <div class="notice">
      <p>
        // TODO(phase-2): the gateway route exists, but no notifications endpoint is implemented in
        order-service.
      </p>
    </div>
  </section>`,
  styles: [
    `
      .page {
        padding-block: 4rem;
      }
      .page h1 {
        font-size: 2.7rem;
        letter-spacing: -0.06em;
      }
      .notice {
        padding: 1.2rem;
        background: white;
        border-radius: var(--radius);
        color: var(--muted);
      }
    `,
  ],
})
export class NotificationsPageComponent {}
