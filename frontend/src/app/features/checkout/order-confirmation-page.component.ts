import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-order-confirmation-page',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page">
    <span class="eyebrow">Thank you</span>
    <h1>Order received</h1>
    <p>Your order was submitted and inventory and payment are being prepared.</p>
    <a class="button" routerLink="/orders">View orders</a>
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
export class OrderConfirmationPageComponent {}
