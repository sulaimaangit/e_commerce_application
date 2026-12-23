import { Injectable, inject } from '@angular/core';
import { Observable, catchError, shareReplay, throwError } from 'rxjs';
import { ApiClient } from '../../core/services/api-client.service';
import { Payment } from '../../core/models/api.models';

/** Public payment settings: which provider the backend uses and, for Stripe, its publishable key. */
export interface PaymentConfig {
  provider: 'stripe' | 'stub' | string;
  publishableKey: string | null;
}

@Injectable({ providedIn: 'root' })
export class PaymentService {
  private readonly api = inject(ApiClient);
  private config$?: Observable<PaymentConfig>;

  getForOrder(orderId: number) {
    return this.api.get<Payment>(`/payments/orders/${orderId}`);
  }

  /** Loaded once per page load; a failed load is not cached, so the next caller tries again. */
  config(): Observable<PaymentConfig> {
    this.config$ ??= this.api.get<PaymentConfig>('/payments/config').pipe(
      catchError((error) => {
        this.config$ = undefined;
        return throwError(() => error);
      }),
      shareReplay(1),
    );
    return this.config$;
  }

  /** Test provider only: completes the payment as if the customer had paid. */
  simulateSuccess(orderId: number) {
    return this.api.post<Payment>(`/payments/orders/${orderId}/simulate-success`, {});
  }
}
