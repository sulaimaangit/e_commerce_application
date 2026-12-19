import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { Cart } from '../../core/models/api.models';
import { CartService } from '../cart/cart.service';
import { OrderService } from '../orders/order.service';

@Component({
  selector: 'app-checkout-page',
  imports: [RouterLink, CurrencyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: ` <section class="container page">
    <span class="eyebrow">Almost yours</span>
    <h1>Checkout</h1>
    @if (loading()) {
      <p>Loading your cart…</p>
    } @else if (error()) {
      <p class="error-text">{{ error() }}</p>
    } @else if (cart(); as value) {
      @if (!value.items.length) {
        <div class="notice">
          <p>Your cart is empty.</p>
          <a routerLink="/catalog">Browse the collection</a>
        </div>
      } @else {
        <div class="notice">
          @for (item of value.items; track item.productId) {
            <p>
              <span>{{ item.productName }} × {{ item.quantity }}</span
              ><strong>{{ item.lineTotal | currency: 'USD' }}</strong>
            </p>
          }
          <hr />
          <p class="total">
            <span>Total</span><strong>{{ value.totalAmount | currency: 'USD' }}</strong>
          </p>
          <button class="button" [disabled]="pending()" (click)="placeOrder()">
            {{ pending() ? 'Placing order…' : 'Place order' }}
          </button>
          <p class="hint">Payment is prepared by the backend after order placement.</p>
        </div>
      }
    }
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
      .notice {
        padding: 1.2rem;
        background: white;
        border-radius: var(--radius);
        line-height: 1.7;
        color: var(--muted);
      }
      .notice a {
        color: var(--brand);
        font-weight: 700;
      }
      .notice p {
        display: flex;
        justify-content: space-between;
        gap: 0.8rem;
      }
      .total {
        font-size: 1.1rem;
      }
      .hint {
        font-size: 0.83rem;
      }
    `,
  ],
})
export class CheckoutPageComponent implements OnInit {
  private readonly cartService = inject(CartService);
  private readonly orders = inject(OrderService);
  private readonly router = inject(Router);
  readonly cart = signal<Cart | null>(null);
  readonly loading = signal(true);
  readonly pending = signal(false);
  readonly error = signal('');
  ngOnInit(): void {
    this.cartService.get().subscribe({
      next: (cart) => {
        this.cart.set(cart);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(error.message);
        this.loading.set(false);
      },
    });
  }
  placeOrder(): void {
    const cart = this.cart();
    if (!cart?.items.length || this.pending()) return;
    this.pending.set(true);
    this.orders
      .create(cart.items.map((item) => ({ productId: item.productId, quantity: item.quantity })))
      .subscribe({
        next: (order) => {
          this.pending.set(false);
          void this.router.navigate(['/checkout/confirmation', order.id]);
        },
        error: (error) => {
          this.error.set(error.message);
          this.pending.set(false);
        },
      });
  }
}
