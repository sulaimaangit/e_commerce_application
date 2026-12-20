import { Injectable, inject } from '@angular/core';
import { catchError, tap, throwError } from 'rxjs';
import { ApiClient } from '../../core/services/api-client.service';
import { CheckoutDetails, Order, OrderItemInput, Page } from '../../core/models/api.models';
@Injectable({ providedIn: 'root' })
export class OrderService {
  private readonly api = inject(ApiClient);
  private idempotencyKey: string | null = null;
  list(page = 0) {
    return this.api.get<Page<Order>>('/orders', { page, size: 12 });
  }
  get(id: number) {
    return this.api.get<Order>(`/orders/${id}`);
  }
  create(items: OrderItemInput[], details: CheckoutDetails = {}) {
    const key = (this.idempotencyKey ??= crypto.randomUUID());
    return this.api.post<Order>('/orders', { items, ...details }, { headers: { 'Idempotency-Key': key } }).pipe(
      tap(() => {
        this.idempotencyKey = null;
      }),
      catchError((error: unknown) => {
        if (isDefinitiveFailure(error)) this.idempotencyKey = null;
        return throwError(() => error);
      }),
    );
  }
  cancel(id: number) {
    return this.api.post<Order>(`/orders/${id}/cancel`, {});
  }
}

function isDefinitiveFailure(error: unknown): boolean {
  if (typeof error !== 'object' || error === null || !('status' in error)) return false;
  const status = (error as { status?: unknown }).status;
  return (
    typeof status === 'number' &&
    status >= 400 &&
    status < 500 &&
    ![408, 409, 425, 429].includes(status)
  );
}
