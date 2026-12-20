import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { ApiClient } from '../../core/services/api-client.service';
import { Order, Page, Product } from '../../core/models/api.models';
import {
  AdjustmentInput,
  AdminOrderDetail,
  AdminOrderPage,
  AdminOrderQuery,
  InventoryDetail,
  InventoryPage,
  InventoryQuery,
  InventoryRow,
  InventoryStock,
  OrderStatus,
  ProductCreateRequest,
  SalesReport,
} from './admin.models';
@Injectable({ providedIn: 'root' })
export class AdminService {
  private readonly api = inject(ApiClient);
  private readonly http = inject(HttpClient);
  orders(page = 0, size = 12) {
    return this.api.get<Page<Order>>('/admin/orders', { page, size });
  }
  /** Filtered, sorted, paged orders with per-status counts for the tabs. */
  searchOrders(query: AdminOrderQuery, size = 20) {
    return this.api.get<AdminOrderPage>('/admin/orders', {
      status: query.status,
      paymentMethod: query.paymentMethod,
      paymentStatus: query.paymentStatus,
      from: query.from,
      to: query.to,
      q: query.q?.trim() || undefined,
      sort: query.sort,
      page: query.page ?? 0,
      size,
    });
  }
  order(id: number) {
    return this.api.get<AdminOrderDetail>(`/admin/orders/${id}`);
  }
  cancelOrder(id: number) {
    return this.api.post<Order>(`/admin/orders/${id}/cancel`, {});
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
  stock(productId: number) {
    return this.api.get<InventoryStock>(`/inventory/stock/${productId}`);
  }
  salesReport() {
    return this.api.get<SalesReport>('/sales');
  }
  searchInventory(query: InventoryQuery, size = 20) {
    return this.api.get<InventoryPage>('/admin/inventory', inventoryParams(query, size));
  }
  inventoryDetail(productId: number) {
    return this.api.get<InventoryDetail>(`/admin/inventory/${productId}`, { movements: 100 });
  }
  adjustStock(productId: number, input: AdjustmentInput) {
    return this.api.post<InventoryDetail>(`/admin/inventory/${productId}/adjustments`, input);
  }
  setThreshold(productId: number, lowStockThreshold: number, expectedVersion?: number) {
    return this.api.patch<InventoryRow>(`/admin/inventory/${productId}/threshold`, {
      lowStockThreshold,
      expectedVersion,
    });
  }
  /** The current filtered list as a CSV file. */
  exportInventory(query: InventoryQuery) {
    return this.http.get('/api/admin/inventory/export', {
      params: inventoryParams({ ...query, page: undefined }, undefined) as never,
      responseType: 'blob',
    });
  }
}

function inventoryParams(query: InventoryQuery, size: number | undefined): Record<string, string | number> {
  const params: Record<string, string | number | undefined> = {
    q: query.q?.trim() || undefined,
    brandId: query.brandId,
    categoryId: query.categoryId,
    subcategoryId: query.subcategoryId,
    status: query.status,
    sort: query.sort,
    page: query.page,
    size,
  };
  return Object.fromEntries(Object.entries(params).filter(([, value]) => value !== undefined)) as Record<
    string,
    string | number
  >;
}
