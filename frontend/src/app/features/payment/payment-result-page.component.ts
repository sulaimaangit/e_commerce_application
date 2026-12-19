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
