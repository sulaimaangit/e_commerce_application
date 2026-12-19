import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { Order, Page } from '../../core/models/api.models';
import { AdminService } from './admin.service';

@Component({
  selector: 'app-admin-orders-page',
  imports: [CurrencyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page">
    <span class="eyebrow">Operations</span>
    <h1>Orders</h1>
    @if (loading()) {
      <p>Loading orders…</p>
    } @else if (error()) {
      <p class="error-text">{{ error() }}</p>
    } @else if (!orders().length) {
      <p>No orders yet.</p>
    } @else {
      @for (order of orders(); track order.id) {
        <article class="surface order">
          <div>
            <strong>Order #{{ order.id }}</strong
            ><small>{{ order.status }} · {{ order.totalAmount | currency: 'USD' }}</small>
          </div>
          <label
            >Status<select
              [value]="order.status"
              (change)="update(order.id, $any($event.target).value)"
              [disabled]="pending() === order.id"
            >
              <option>CONFIRMED</option>
              <option>PACKED</option>
              <option>SHIPPED</option>
              <option>DELIVERED</option>
            </select></label
          >
        </article>
      }
      <nav class="paging">
        <button
          class="button button-secondary"
          [disabled]="page() === 0"
          (click)="load(page() - 1)"
        >
          Previous</button
        ><span>Page {{ page() + 1 }} of {{ pages() }}</span
        ><button
          class="button button-secondary"
          [disabled]="page() + 1 >= pages()"
          (click)="load(page() + 1)"
        >
          Next
        </button>
      </nav>
    }
  </section>`,
  styles: [
    `
      .page {
        padding-block: 3rem;
        max-width: 56rem;
      }
      .page h1 {
        font-size: 2.7rem;
        letter-spacing: -0.06em;
      }
      .order {
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 1rem;
        margin: 0.7rem 0;
        padding: 1rem;
      }
      .order small {
        display: block;
        color: var(--muted);
        margin-top: 0.4rem;
      }
      .order label {
        display: grid;
        gap: 0.25rem;
        font-size: 0.75rem;
        color: var(--muted);
      }
      select {
        min-height: 2.5rem;
        border: 1px solid var(--line);
        border-radius: 0.5rem;
        padding: 0.4rem;
        background: white;
        color: var(--ink);
      }
      .paging {
        display: flex;
        align-items: center;
        justify-content: center;
        gap: 1rem;
        margin-top: 1.5rem;
      }
    `,
  ],
})
export class AdminOrdersPageComponent implements OnInit {
  private readonly service = inject(AdminService);
  readonly orders = signal<Order[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly page = signal(0);
  readonly pages = signal(1);
  readonly pending = signal<number | null>(null);
  ngOnInit(): void {
    this.load(0);
  }
  load(page: number): void {
    this.page.set(page);
    this.loading.set(true);
    this.error.set('');
    this.service.orders(page).subscribe({
      next: (result) => {
        this.orders.set(result.content);
        this.pages.set(Math.max(1, result.totalPages));
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(error.message);
        this.loading.set(false);
      },
    });
  }
  update(id: number, status: string): void {
    this.pending.set(id);
    this.service.updateOrder(id, status).subscribe({
      next: () => {
        this.pending.set(null);
        this.load(this.page());
      },
      error: (error) => {
        this.error.set(error.message);
        this.pending.set(null);
      },
    });
  }
}
