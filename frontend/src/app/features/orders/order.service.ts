import { Injectable, inject } from '@angular/core';
import { ApiClient } from '../../core/services/api-client.service';
import { Order, OrderItemInput, Page } from '../../core/models/api.models';
@Injectable({ providedIn: 'root' })
export class OrderService {
  private readonly api = inject(ApiClient);
  list(page = 0) {
    return this.api.get<Page<Order>>('/orders', { page, size: 12 });
  }
  get(id: number) {
    return this.api.get<Order>(`/orders/${id}`);
  }
  create(items: OrderItemInput[]) {
    return this.api.post<Order>('/orders', { items });
  }
  cancel(id: number) {
    return this.api.post<Order>(`/orders/${id}/cancel`, {});
  }
  // TODO(phase-2): add client-generated idempotency key when backend supports it.
}
