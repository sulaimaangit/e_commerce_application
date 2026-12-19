import { Injectable, inject } from '@angular/core';
import { ApiClient } from '../../core/services/api-client.service';
import { Payment } from '../../core/models/api.models';
@Injectable({ providedIn: 'root' })
export class PaymentService {
  private readonly api = inject(ApiClient);
  getForOrder(orderId: number) {
    return this.api.get<Payment>(`/payments/orders/${orderId}`);
  }
}
