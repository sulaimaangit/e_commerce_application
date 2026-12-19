import { Injectable, inject } from '@angular/core';
import { ApiClient } from '../../core/services/api-client.service';
import { Order, Page, Product } from '../../core/models/api.models';
import { InventoryStock } from './admin.models';
@Injectable({ providedIn: 'root' })
export class AdminService {
  private readonly api = inject(ApiClient);
  orders(page = 0) {
    return this.api.get<Page<Order>>('/admin/orders', { page, size: 12 });
  }
  updateOrder(id: number, status: string) {
    return this.api.patch<Order>(`/admin/orders/${id}/status`, { status });
  }
  sales() {
    return this.api.get<unknown>('/sales');
  }
  createProduct(input: unknown) {
    return this.api.post<Product>('/products', input);
  }
  createCategory(input: unknown) {
    return this.api.post<unknown>('/categories', input);
  }
  stock(productId: number) {
    return this.api.get<InventoryStock>(`/inventory/stock/${productId}`);
  }
  // TODO(phase-2): inventory mutations and sales endpoint are absent.
}
