import { CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Order } from '../../core/models/api.models';
import { OrderService } from './order.service';
import { canPayOnline } from '../payment/payment-rules';

@Component({
  selector: 'app-order-detail-page',
  imports: [CurrencyPipe, DatePipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './order-detail-page.component.html',
  styleUrl: './order-detail-page.component.scss',
})
export class OrderDetailPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly service = inject(OrderService);
  readonly order = signal<Order | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly cancelling = signal(false);
  readonly confirmCancel = signal(false);
  readonly actionError = signal('');
  readonly actionMessage = signal('');
  ngOnInit(): void {
    this.service.get(Number(this.route.snapshot.paramMap.get('id'))).subscribe({
      next: (order) => {
        this.order.set(order);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(error.message);
        this.loading.set(false);
      },
    });
  }

  canPay(): boolean {
    return canPayOnline(this.order());
  }

  canCancel(): boolean {
    const status = this.order()?.status;
    return status === 'PENDING' || status === 'CONFIRMED';
  }

  cancelOrder(): void {
    const order = this.order();
    if (!order || !this.canCancel() || this.cancelling()) return;

    this.cancelling.set(true);
    this.actionError.set('');
    this.actionMessage.set('');
    this.service.cancel(order.id).subscribe({
      next: (cancelledOrder) => {
        this.order.set(cancelledOrder);
        this.confirmCancel.set(false);
        this.actionMessage.set('Your order was cancelled.');
        this.cancelling.set(false);
      },
      error: (error: { message?: string }) => {
        this.actionError.set(
          error.message || 'We could not cancel this order. Refresh and try again.',
        );
        this.cancelling.set(false);
      },
    });
  }
}
