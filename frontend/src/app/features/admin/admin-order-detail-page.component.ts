import { CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BadgeComponent } from '../../shared/badge.component';
import { CopyButtonComponent } from '../../shared/copy-button.component';
import { apiErrorMessage } from '../../core/forms/api-field-errors';
import { AdminService } from './admin.service';
import { AdminOrderDetail, OrderStatus } from './admin.models';
import {
  IST,
  IST_DATE_TIME,
  ORDER_STATUS_LABEL,
  PAYMENT_METHOD_LABEL,
  PAYMENT_STATUS_LABEL,
  orderStatusTone,
  paymentStatusTone,
} from './admin-labels';

type PendingAction = { kind: 'status'; to: OrderStatus } | { kind: 'cancel' };

@Component({
  selector: 'app-admin-order-detail-page',
  imports: [RouterLink, CurrencyPipe, DatePipe, BadgeComponent, CopyButtonComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-order-detail-page.component.html',
  styleUrl: './admin-order-detail-page.component.scss',
})
export class AdminOrderDetailPageComponent implements OnInit {
  private readonly admin = inject(AdminService);
  private readonly route = inject(ActivatedRoute);

  readonly orderId = Number(this.route.snapshot.paramMap.get('id'));
  readonly ist = IST;
  readonly dateTime = IST_DATE_TIME;
  readonly statusLabel = ORDER_STATUS_LABEL;
  readonly methodLabel = PAYMENT_METHOD_LABEL;
  readonly payLabel = PAYMENT_STATUS_LABEL;
  readonly statusTone = orderStatusTone;
  readonly payTone = paymentStatusTone;

  readonly order = signal<AdminOrderDetail | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly actionError = signal('');
  readonly notice = signal('');
  readonly pending = signal<PendingAction | null>(null);
  readonly busy = signal(false);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.admin.order(this.orderId).subscribe({
      next: (order) => {
        this.order.set(order);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(apiErrorMessage(e, 'Could not load this order.'));
        this.loading.set(false);
      },
    });
  }

  ask(action: PendingAction): void {
    this.actionError.set('');
    this.notice.set('');
    this.pending.set(action);
  }
  dismiss(): void {
    this.pending.set(null);
  }

  describe(action: PendingAction): string {
    return action.kind === 'cancel'
      ? 'Cancel this order? Reserved stock is released and a payment already taken is refunded.'
      : `Move this order to “${ORDER_STATUS_LABEL[action.to]}”? The customer's order status will change.`;
  }

  confirm(): void {
    const action = this.pending();
    if (!action || this.busy()) return;
    this.busy.set(true);
    this.actionError.set('');
    const request =
      action.kind === 'cancel'
        ? this.admin.cancelOrder(this.orderId)
        : this.admin.updateOrder(this.orderId, action.to);
    request.subscribe({
      next: () => {
        this.busy.set(false);
        this.pending.set(null);
        this.notice.set(action.kind === 'cancel' ? 'Order cancelled.' : `Order moved to ${ORDER_STATUS_LABEL[action.to]}.`);
        this.load();
      },
      error: (e) => {
        this.busy.set(false);
        this.pending.set(null);
        this.actionError.set(apiErrorMessage(e, 'That change could not be made.'));
        this.load();
      },
    });
  }

  addressLines(order: AdminOrderDetail): string[] {
    const s = order.shipping;
    if (!s) return [];
    return [s.recipientName, s.line1, s.line2 ?? '', `${s.city}, ${s.state} ${s.postalCode}`, s.country, s.phone].filter(
      (line) => !!line,
    );
  }
}
