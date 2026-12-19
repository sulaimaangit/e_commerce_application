import { CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Order } from '../../core/models/api.models';
import { OrderService } from './order.service';

@Component({
  selector: 'app-orders-page',
  imports: [CurrencyPipe, DatePipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page">
    <span class="eyebrow">Your account</span>
    <h1>Your orders</h1>
    @if (loading()) {
      <p>Loading your orders…</p>
    } @else if (error()) {
      <p class="error-text">{{ error() }}</p>
    } @else if (!orders().length) {
      <div class="notice">
        <p>No orders just yet.</p>
        <a class="button" routerLink="/catalog">Find something useful</a>
      </div>
    } @else {
      @for (order of orders(); track order.id) {
        <a class="order surface" [routerLink]="['/orders', order.id]"
          ><div>
            <strong>Order #{{ order.id }}</strong
            ><span>{{ order.createdAt | date: 'mediumDate' }} · {{ order.status }}</span>
          </div>
          <strong>{{ order.totalAmount | currency: 'USD' }}</strong></a
        >
      }
    }
  </section>`,
  styles: [
    `
      .page {
        padding-block: 3rem;
        max-width: 54rem;
      }
      .page h1 {
        font-size: 2.7rem;
        letter-spacing: -0.06em;
      }
      .page > p {
        color: var(--muted);
      }
      .notice {
        padding: 1.2rem;
        background: white;
        border-radius: var(--radius);
        color: var(--muted);
      }
      .order {
        display: flex;
        justify-content: space-between;
        align-items: center;
        margin: 0.7rem 0;
        padding: 1rem;
        text-decoration: none;
      }
      .order span {
        display: block;
        color: var(--muted);
        font-size: 0.85rem;
        margin-top: 0.35rem;
      }
    `,
  ],
})
export class OrdersPageComponent implements OnInit {
  private readonly service = inject(OrderService);
  readonly orders = signal<Order[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  ngOnInit(): void {
    this.service.list().subscribe({
      next: (page) => {
        this.orders.set(page.content);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(error.message);
        this.loading.set(false);
      },
    });
  }
}
