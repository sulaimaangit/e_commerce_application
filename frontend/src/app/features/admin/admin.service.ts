import { Injectable, inject } from '@angular/core';
import { ApiClient } from '../../core/services/api-client.service';
import { Category, Order, Page, Product } from '../../core/models/api.models';
import {
  CategoryCreateRequest,
  InventoryStock,
  OrderStatus,
  ProductCreateRequest,
  SalesReport,
} from './admin.models';
@Injectable({ providedIn: 'root' })
export class AdminService {
  private readonly api = inject(ApiClient);
  orders(page = 0, size = 12) {
    return this.api.get<Page<Order>>('/admin/orders', { page, size });
  }
  updateOrder(id: number, status: OrderStatus) {
    return this.api.patch<Order>(`/admin/orders/${id}/status`, { status });
  }
  createProduct(input: ProductCreateRequest) {
    return this.api.post<Product>('/products', input);
  }
  updateProduct(id: number, input: ProductCreateRequest) {
    return this.api.put<Product>(`/products/${id}`, input);
  }
  deleteProduct(id: number) {
    return this.api.delete<void>(`/products/${id}`);
  }
  createCategory(input: CategoryCreateRequest) {
    return this.api.post<Category>('/categories', input);
  }
  stock(productId: number) {
    return this.api.get<InventoryStock>(`/inventory/stock/${productId}`);
  }
  salesReport() {
    return this.api.get<SalesReport>('/sales');
  }
  // TODO(phase-2): inventory mutations are absent.
}
