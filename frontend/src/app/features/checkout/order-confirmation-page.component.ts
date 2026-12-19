import { CurrencyPipe } from '@angular/common';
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
import { EMPTY, catchError, exhaustMap, filter, takeWhile, tap, timer } from 'rxjs';
import { Order } from '../../core/models/api.models';
import { OrderService } from '../orders/order.service';

@Component({
  selector: 'app-order-confirmation-page',
  imports: [CurrencyPipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './order-confirmation-page.component.html',
  styleUrl: './order-confirmation-page.component.scss',
})
export class OrderConfirmationPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly orders = inject(OrderService);
  private readonly destroyRef = inject(DestroyRef);
  readonly order = signal<Order | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  private orderId = 0;

  ngOnInit(): void {
    this.orderId = Number(this.route.snapshot.paramMap.get('id'));
    timer(0, 30_000)
      .pipe(
        filter(() => document.visibilityState === 'visible'),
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
