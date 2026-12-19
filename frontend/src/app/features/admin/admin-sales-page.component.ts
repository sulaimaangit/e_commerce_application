import { ChangeDetectionStrategy, Component } from '@angular/core';

@Component({
  selector: 'app-admin-sales-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page">
    <span class="eyebrow">Reports</span>
    <h1>Sales</h1>
    <p>// TODO(phase-2): /api/sales is routed and admin-protected but has no controller.</p>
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
export class AdminSalesPageComponent {}
