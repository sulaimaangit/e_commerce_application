import { CurrencyPipe, DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  computed,
  inject,
  signal,
} from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, Subscription, catchError, exhaustMap, filter, takeWhile, tap, timer } from 'rxjs';
import { Payment } from '../../core/models/api.models';
import { PayNowComponent } from './pay-now.component';
import { PaymentService } from './payment.service';

const FAST_MS = 2_000;
const FAST_FOR_MS = 60_000;
const SLOW_EVERY = 15; // 15 × 2 s = 30 s

export const PAYMENT_STATUS_TEXT: Record<string, string> = {
  REQUIRES_PAYMENT: 'Awaiting payment',
  SUCCEEDED: 'Paid',
  FAILED: 'Failed',
  CANCELED: 'Cancelled',
  REFUNDED: 'Refunded',
};

@Component({
  selector: 'app-payment-result-page',
  imports: [CurrencyPipe, DatePipe, RouterLink, PayNowComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './payment-result-page.component.html',
  styleUrl: './payment-result-page.component.scss',
})
export class PaymentResultPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly service = inject(PaymentService);
  private readonly destroyRef = inject(DestroyRef);
  readonly payment = signal<Payment | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  /** The customer just paid (here, or before a bank redirect brought them back) and we wait for the webhook. */
  readonly confirming = signal(false);
  /** Stripe sends customers back with redirect_status=failed when a bank redirect was declined or abandoned. */
  readonly redirectFailed = signal(false);
  readonly statusText = computed(() => {
    const status = this.payment()?.status ?? '';
    return PAYMENT_STATUS_TEXT[status] ?? status;
  });
  readonly canPay = computed(() => {
    const p = this.payment();
    return (
      !!p?.clientSecret &&
      p.status === 'REQUIRES_PAYMENT' &&
      p.paymentMethod !== 'CASH_ON_DELIVERY' &&
      !this.confirming()
    );
  });
  orderId = 0;
  private polling?: Subscription;

  ngOnInit(): void {
    this.orderId = Number(this.route.snapshot.paramMap.get('orderId'));
    const query = this.route.snapshot.queryParamMap;
    const redirect = query.get('redirect_status');
    this.redirectFailed.set(redirect === 'failed');
    this.confirming.set(redirect === 'succeeded' || redirect === 'processing');
    this.poll();
  }

  onPaid(): void {
    this.redirectFailed.set(false);
    this.confirming.set(true);
    this.poll();
  }

  private poll(): void {
    this.polling?.unsubscribe();
    const started = Date.now();
    this.polling = timer(0, FAST_MS)
      .pipe(
        filter(
          (tick) =>
            document.visibilityState === 'visible' &&
            (Date.now() - started < FAST_FOR_MS || tick % SLOW_EVERY === 0),
        ),
        exhaustMap(() =>
          this.service.getForOrder(this.orderId).pipe(
            tap((payment) => {
              this.payment.set(payment);
              if (payment.status !== 'REQUIRES_PAYMENT') this.confirming.set(false);
              this.error.set('');
              this.loading.set(false);
            }),
            catchError((error: { message?: string }) => {
              this.error.set(error.message || 'Payment is not available yet.');
              this.loading.set(false);
              return EMPTY;
            }),
          ),
        ),
        // stop once the payment is settled one way or the other
        takeWhile((payment) => payment.status === 'REQUIRES_PAYMENT', true),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe();
  }
}
