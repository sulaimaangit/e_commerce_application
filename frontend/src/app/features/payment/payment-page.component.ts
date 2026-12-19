import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-payment-page',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page">
    <span class="eyebrow">Payment</span>
    <h1>Payment details</h1>
    <p>
      Payment intents are created by the backend after inventory is reserved. Open an order to
      review its current payment status.
    </p>
    <a class="button button-secondary" routerLink="/orders">View your orders</a>
  </section>`,
  styles: [
    `
      .page {
        padding-block: 4rem;
        max-width: 48rem;
      }
      .page h1 {
        font-size: 2.7rem;
        letter-spacing: -0.06em;
      }
      .page p {
        color: var(--muted);
        line-height: 1.7;
      }
    `,
  ],
})
export class PaymentPageComponent {}
