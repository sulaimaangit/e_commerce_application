import { CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { EMPTY, catchError, exhaustMap, filter, timer } from 'rxjs';
import { Order } from '../../core/models/api.models';
import { OrderService } from './order.service';
import { canPayOnline } from '../payment/payment-rules';
import { ORDER_STEPS, isFinal, statusDetail, statusStep, statusTitle } from './order-status';

/** How often an order that is still moving is re-read while its page is visible. */
export const ORDER_REFRESH_MS = 10_000;

export interface TimelineStep {
  status: string;
  label: string;
  state: 'done' | 'current' | 'upcoming' | 'cancelled';
  at: string | null;
  note: string | null;
}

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
  private readonly destroyRef = inject(DestroyRef);
  private readonly orderId = Number(this.route.snapshot.paramMap.get('id'));
  readonly order = signal<Order | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly cancelling = signal(false);
  readonly confirmCancel = signal(false);
  readonly actionError = signal('');
  readonly actionMessage = signal('');
  readonly title = computed(() => statusTitle(this.order()?.status));
  readonly detail = computed(() => statusDetail(this.order()?.status));
  readonly live = computed(() => !!this.order() && !isFinal(this.order()?.status));
  readonly steps = computed(() => buildSteps(this.order()));

  ngOnInit(): void {
    this.service.get(this.orderId).subscribe({
      next: (order) => {
        this.order.set(order);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(error.message);
        this.loading.set(false);
      },
    });
    // Keep the page current while the order moves through the warehouse: re-read it quietly, skipping
    // hidden tabs and finished orders. A failed refresh keeps what is on screen.
    timer(ORDER_REFRESH_MS, ORDER_REFRESH_MS)
      .pipe(
        filter(() => this.live() && !this.cancelling() && document.visibilityState !== 'hidden'),
        exhaustMap(() => this.service.get(this.orderId).pipe(catchError(() => EMPTY))),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((order) => this.order.set(order));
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
        // The cancel response has no history; keep the timeline we have and add the cancellation.
        this.order.set({
          ...cancelledOrder,
          timeline: [...(order.timeline ?? []), { status: 'CANCELLED', at: cancelledOrder.updatedAt, note: 'Cancelled by customer' }],
        });
        this.confirmCancel.set(false);
        this.actionMessage.set('Your order was cancelled.');
        this.cancelling.set(false);
      },
      error: (error: { message?: string }) => {
        this.actionError.set(error.message || 'We could not cancel this order. Refresh and try again.');
        this.cancelling.set(false);
      },
    });
  }
}

/**
 * The five delivery steps with the time each was reached (the latest time, if an order went back to a step,
 * e.g. after an edit). A cancelled order shows the steps it reached and then the cancellation.
 */
export function buildSteps(order: Order | null): TimelineStep[] {
  if (!order) return [];
  const timeline = order.timeline ?? [];
  const reached = (status: string) => [...timeline].reverse().find((entry) => entry.status === status) ?? null;
  const currentIndex = ORDER_STEPS.indexOf(order.status as (typeof ORDER_STEPS)[number]);

  if (order.status === 'CANCELLED') {
    const done = ORDER_STEPS.filter((status) => reached(status)).map((status) => {
      const entry = reached(status)!;
      return { status, label: statusStep(status), state: 'done' as const, at: entry.at, note: null };
    });
    const cancelled = reached('CANCELLED');
    return [...done, { status: 'CANCELLED', label: statusStep('CANCELLED'), state: 'cancelled', at: cancelled?.at ?? order.updatedAt, note: cancelled?.note ?? null }];
  }
  return ORDER_STEPS.map((status, index) => {
    const entry = reached(status);
    const state = index < currentIndex ? 'done' : index === currentIndex ? 'current' : 'upcoming';
    // The first step has always happened, even on an order with no recorded history.
    const at = entry?.at ?? (index === 0 ? order.createdAt : index === currentIndex ? order.updatedAt : null);
    return { status, label: statusStep(status), state, at: state === 'upcoming' ? null : at, note: entry?.note ?? null };
  });
}
