import { CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Order } from '../../core/models/api.models';
import { ProductService } from '../catalog/product.service';
import { AdminService } from './admin.service';

@Component({
  selector: 'app-admin-dashboard-page',
  imports: [CurrencyPipe, DatePipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-dashboard-page.component.html',
  styleUrl: './admin-dashboard-page.component.scss',
})
export class AdminDashboardPageComponent implements OnInit {
  private readonly admin = inject(AdminService);
  private readonly productsService = inject(ProductService);
  readonly recentOrders = signal<Order[]>([]);
  readonly orderCount = signal<number | null>(null);
  readonly productCount = signal<number | null>(null);
  readonly ordersLoading = signal(true);
  readonly productsLoading = signal(true);
  readonly ordersError = signal('');
  readonly productsError = signal('');

  ngOnInit(): void {
    this.admin.orders(0, 5).subscribe({
      next: (page) => {
        this.recentOrders.set(page.content);
        this.orderCount.set(page.totalElements);
        this.ordersLoading.set(false);
      },
      error: (error) => {
        this.ordersError.set(error.message || 'Could not load recent orders.');
        this.ordersLoading.set(false);
      },
    });

    this.productsService.search('', 0, 1).subscribe({
      next: (page) => {
        this.productCount.set(page.totalElements);
        this.productsLoading.set(false);
      },
      error: (error) => {
        this.productsError.set(error.message || 'Could not load product totals.');
        this.productsLoading.set(false);
      },
    });
  }
}
