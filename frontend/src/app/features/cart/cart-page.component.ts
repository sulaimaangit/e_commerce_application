import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Cart } from '../../core/models/api.models';
import { CartService } from './cart.service';
@Component({
  selector: 'app-cart-page',
  imports: [CurrencyPipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page">
    <span class="eyebrow">Your picks</span>
    <h1>Your cart</h1>
    @if (loading()) {
      <p>Loading your cart…</p>
    } @else if (error()) {
      <p class="error-text">{{ error() }}</p>
      <button class="button" (click)="load()">Try again</button>
    } @else if (!cart()?.items?.length) {
      <div class="empty">
        <p>Your cart is taking a little breather.</p>
        <a class="button" routerLink="/catalog">Explore the collection</a>
      </div>
    } @else {
      <div class="cart-list">
        @for (item of cart()!.items; track item.productId) {
          <article class="row">
            <div>
              <a [routerLink]="['/catalog', item.productId]">{{ item.productName }}</a
              ><small>Qty {{ item.quantity }}</small>
            </div>
            <strong>{{ item.lineTotal | currency: 'USD' }}</strong>
          </article>
        }
        <div class="total">
          <span>Subtotal</span><strong>{{ cart()!.totalAmount | currency: 'USD' }}</strong>
        </div>
        <a class="button" routerLink="/checkout">Continue to checkout</a>
      </div>
    }
  </section>`,
  styles: [
    `
      .page {
        padding-block: 3rem;
        max-width: 54rem;
      }
      .page h1 {
        font-size: clamp(2.3rem, 8vw, 3.5rem);
        letter-spacing: -0.06em;
        margin: 0.5rem 0 2rem;
      }
      .empty {
        padding: 2rem;
        background: white;
        border-radius: var(--radius);
        color: var(--muted);
      }
      .cart-list {
        padding: 1rem;
        background: white;
        border: 1px solid var(--line);
        border-radius: var(--radius);
      }
      .row,
      .total {
        display: flex;
        justify-content: space-between;
        align-items: center;
        padding: 1rem 0;
        border-bottom: 1px solid var(--line);
      }
      .row a {
        font-weight: 700;
        text-decoration: none;
      }
      .row small {
        display: block;
        color: var(--muted);
        margin-top: 0.3rem;
      }
      .total {
        border: 0;
        font-size: 1.1rem;
      }
      .error-text {
        margin-block: 2rem;
      }
    `,
  ],
})
export class CartPageComponent implements OnInit {
  private readonly service = inject(CartService);
  readonly cart = signal<Cart | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  ngOnInit() {
    this.load();
  }
  load() {
    this.loading.set(true);
    this.service.get().subscribe({
      next: (v) => {
        this.cart.set(v);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(e.message);
        this.loading.set(false);
      },
    });
  }
}
