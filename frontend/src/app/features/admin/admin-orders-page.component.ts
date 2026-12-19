import { CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { Order, Page } from '../../core/models/api.models';
import { AdminService } from './admin.service';
import { OrderStatus } from './admin.models';

@Component({
  selector: 'app-admin-orders-page',
  imports: [CurrencyPipe, DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-orders-page.component.html',
  styleUrl: './admin-orders-page.component.scss',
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
  update(id: number, status: OrderStatus): void {
    if (this.pending() !== null) return;
    this.pending.set(id);
    this.error.set('');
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

  nextStatus(status: string): OrderStatus | null {
    switch (status) {
      case 'CONFIRMED':
        return 'PACKED';
      case 'PACKED':
        return 'SHIPPED';
      case 'SHIPPED':
        return 'DELIVERED';
      default:
        return null;
    }
  }
}
