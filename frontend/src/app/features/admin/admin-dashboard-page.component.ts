import { ChangeDetectionStrategy, Component } from '@angular/core';

@Component({
  selector: 'app-admin-dashboard-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page">
    <span class="eyebrow">Field & Form</span>
    <h1>Admin dashboard</h1>
    <p>// TODO(phase-2): sales summary endpoint is routed but not implemented.</p>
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
      .page p {
        color: var(--muted);
      }
    `,
  ],
})
export class AdminDashboardPageComponent {}
