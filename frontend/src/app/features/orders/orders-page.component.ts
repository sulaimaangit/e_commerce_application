import { CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Order } from '../../core/models/api.models';
import { OrderService } from './order.service';
import { statusTitle } from './order-status';

@Component({
  selector: 'app-orders-page',
  imports: [CurrencyPipe, DatePipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './orders-page.component.html',
  styleUrl: './orders-page.component.scss',
})
export class OrdersPageComponent implements OnInit {
  readonly statusTitle = statusTitle;
  private readonly service = inject(OrderService);
  readonly orders = signal<Order[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly page = signal(0);
  readonly pages = signal(1);
  readonly total = signal(0);

  ngOnInit(): void {
    this.load(0);
  }

  load(page: number): void {
    this.page.set(page);
    this.loading.set(true);
    this.error.set('');
    this.service.list(page).subscribe({
      next: (page) => {
        this.orders.set(page.content);
        this.pages.set(Math.max(1, page.totalPages));
        this.total.set(page.totalElements);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(error.message);
        this.loading.set(false);
      },
    });
  }
}
