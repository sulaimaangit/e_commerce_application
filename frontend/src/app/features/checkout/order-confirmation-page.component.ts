import { CurrencyPipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  computed,
  inject,
  signal,
} from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, catchError, exhaustMap, filter, takeWhile, tap, timer } from 'rxjs';
import { Order } from '../../core/models/api.models';
import { OrderService } from '../orders/order.service';
import { PayNowComponent } from '../payment/pay-now.component';
import { canPayOnline } from '../payment/payment-rules';

/** While payment is being set up the page checks every 2 s (for up to a minute), afterwards every 30 s. */
const FAST_MS = 2_000;
const FAST_FOR_MS = 60_000;
const SLOW_EVERY = 15; // ticks: 15 × 2 s = 30 s

@Component({
  selector: 'app-order-confirmation-page',
  imports: [CurrencyPipe, RouterLink, PayNowComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './order-confirmation-page.component.html',
  styleUrl: './order-confirmation-page.component.scss',
})
export class OrderConfirmationPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly orders = inject(OrderService);
  private readonly destroyRef = inject(DestroyRef);
  readonly order = signal<Order | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly canPay = computed(() => canPayOnline(this.order()));
  private orderId = 0;

  ngOnInit(): void {
    this.orderId = Number(this.route.snapshot.paramMap.get('id'));
    const started = Date.now();
    timer(0, FAST_MS)
      .pipe(
        filter((tick) => {
          if (document.visibilityState !== 'visible') return false;
          const settingUp =
            !this.order()?.paymentClientSecret && Date.now() - started < FAST_FOR_MS;
          return settingUp || tick % SLOW_EVERY === 0;
        }),
        exhaustMap(() =>
          this.orders.get(this.orderId).pipe(
            tap((order) => {
              this.order.set(order);
              this.loading.set(false);
              this.error.set('');
            }),
            catchError((error: { message?: string }) => {
              this.error.set(error.message || 'We could not load this order.');
              this.loading.set(false);
              return EMPTY;
            }),
          ),
        ),
        takeWhile((order) => order.status === 'PENDING', true),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe();
  }

  /** The provider accepted the payment: the result page follows the order until it is confirmed. */
  onPaid(): void {
    void this.router.navigate(['/payment/result', this.orderId]);
  }

  loadOnce(): void {
    this.loading.set(true);
    this.error.set('');
    this.orders.get(this.orderId).subscribe({
      next: (order) => {
        this.order.set(order);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(error.message || 'We could not load this order.');
        this.loading.set(false);
      },
    });
  }
}
