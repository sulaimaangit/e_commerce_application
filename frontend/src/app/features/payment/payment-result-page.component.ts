import { CurrencyPipe, DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  inject,
  signal,
} from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Payment } from '../../core/models/api.models';
import { PaymentService } from './payment.service';
import { EMPTY, catchError, exhaustMap, filter, takeWhile, tap, timer } from 'rxjs';

@Component({
  selector: 'app-payment-result-page',
  imports: [CurrencyPipe, DatePipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page">
    <a routerLink="/orders">← Your orders</a><span class="eyebrow">Payment status</span>
    <h1>Payment update</h1>
    @if (loading()) {
      <p>Checking payment…</p>
    } @else {
      @if (error()) {
        <p class="error-text" role="status">{{ error() }}</p>
      }
      @if (payment(); as value) {
        <div class="surface payment">
          <strong>{{ value.status }}</strong><span>{{
            value.amount | currency: value.currency
          }}</span
          ><small>Updated {{ value.createdAt | date: 'medium' }}</small>
        </div>
        @if (value.status === 'REQUIRES_PAYMENT') {
          <p class="hint">
            The payment intent is ready, but this frontend has no Stripe publishable key or
            Stripe.js card form configured.
          </p>
        }
      } @else {
        <p>Payment setup is still in progress. We’ll check again while this page is open.</p>
      }
    }
  </section>`,
  styles: [
    `
      .page {
        padding-block: 4rem;
        max-width: 48rem;
      }
      .page > a {
        display: block;
        color: var(--brand);
        text-decoration: none;
        font-weight: 700;
        margin-bottom: 1rem;
      }
      .page h1 {
        font-size: 2.7rem;
        letter-spacing: -0.06em;
      }
      .page p {
        color: var(--muted);
      }
      .payment {
        display: grid;
        gap: 0.6rem;
        padding: 1.2rem;
        margin-top: 1.5rem;
      }
      .payment strong {
        font-size: 1.2rem;
      }
      .payment small {
        color: var(--muted);
      }
      .hint {
        color: var(--muted);
        line-height: 1.6;
      }
    `,
  ],
})
export class PaymentResultPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly service = inject(PaymentService);
  private readonly destroyRef = inject(DestroyRef);
  readonly payment = signal<Payment | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  ngOnInit(): void {
    const orderId = Number(this.route.snapshot.paramMap.get('orderId'));
    timer(0, 30_000)
      .pipe(
        filter(() => document.visibilityState === 'visible'),
        exhaustMap(() =>
          this.service.getForOrder(orderId).pipe(
            tap((payment) => {
              this.payment.set(payment);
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
        takeWhile((payment) => payment.status === 'REQUIRES_PAYMENT', true),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe();
  }
}
