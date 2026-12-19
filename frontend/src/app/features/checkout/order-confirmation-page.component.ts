import { CurrencyPipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  inject,
  signal,
} from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, catchError, exhaustMap, filter, takeWhile, tap, timer } from 'rxjs';
import { Order } from '../../core/models/api.models';
import { OrderService } from '../orders/order.service';

@Component({
  selector: 'app-order-confirmation-page',
  imports: [CurrencyPipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page">
    <span class="eyebrow">Thank you</span>
    <h1>Order update</h1>
    @if (loading()) {
      <p>Loading your order…</p>
    } @else if (error()) {
      <div class="notice" role="alert">
        <p>{{ error() }}</p>
        <button class="button button-secondary" (click)="loadOnce()">Try again</button>
      </div>
    } @else if (order(); as value) {
      <div class="surface summary">
        <div>
          <span>Order</span><strong>#{{ value.id }}</strong>
        </div>
        <div>
          <span>Status</span><strong>{{ value.status }}</strong>
        </div>
        <div>
          <span>Total</span><strong>{{ value.totalAmount | currency: 'USD' }}</strong>
        </div>
        @for (item of value.items; track item.productId) {
          <div class="item">
            <span>{{ item.productName }} × {{ item.quantity }}</span
            ><strong>{{ item.lineTotal | currency: 'USD' }}</strong>
          </div>
        }
      </div>
      @if (value.status === 'PENDING') {
        <p class="hint">
          We’re waiting for inventory and payment processing. This page checks again every 30
          seconds while it is open.
        </p>
      } @else if (value.status === 'CONFIRMED') {
        <p class="success">Your order is confirmed.</p>
      } @else if (value.status === 'CANCELLED') {
        <p class="error-text">
          This order could not be completed. Your cart may still contain its items.
        </p>
      }
      @if (value.paymentIntentId) {
        <a class="button button-secondary" [routerLink]="['/payment/result', value.id]"
          >View payment status</a
        >
        @if (value.paymentClientSecret) {
          <p class="hint">
            A payment intent is ready. Completing card payment requires a Stripe publishable key and
            Stripe.js, which are not configured in this frontend.
          </p>
        }
      }
    }
    <a class="orders-link" routerLink="/orders">View all orders</a>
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
      .summary {
        display: grid;
        gap: 0.8rem;
        max-width: 32rem;
        padding: 1.2rem;
      }
      .summary div {
        display: flex;
        justify-content: space-between;
      }
      .summary span,
      .hint {
        color: var(--muted);
      }
      .success {
        color: var(--brand) !important;
        font-weight: 700;
      }
      .orders-link {
        display: inline-block;
        margin: 1rem;
      }
    `,
  ],
})
export class OrderConfirmationPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly orders = inject(OrderService);
  private readonly destroyRef = inject(DestroyRef);
  readonly order = signal<Order | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  private orderId = 0;

  ngOnInit(): void {
    this.orderId = Number(this.route.snapshot.paramMap.get('id'));
    timer(0, 30_000)
      .pipe(
        filter(() => document.visibilityState === 'visible'),
        exhaustMap(() =>
          this.orders.get(this.orderId).pipe(
            tap((order) => {
              this.order.set(order);
              this.loading.set(false);
              this.error.set('');
            }),
            catchError((error: { message?: string }) => {
              this.error.set(error.message || 'We could not load this order.');
              this.loading.set(false);
              return EMPTY;
            }),
          ),
        ),
        takeWhile((order) => order.status === 'PENDING', true),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe();
  }

  loadOnce(): void {
    this.loading.set(true);
    this.error.set('');
    this.orders.get(this.orderId).subscribe({
      next: (order) => {
        this.order.set(order);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(error.message || 'We could not load this order.');
        this.loading.set(false);
      },
    });
  }
}
