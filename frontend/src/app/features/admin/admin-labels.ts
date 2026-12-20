import { BadgeTone } from '../../shared/badge.component';
import { MovementType, OrderStatus, PaymentMethod, PaymentStatus, StockStatus } from './admin.models';

export const ORDER_STATUS_LABEL: Record<OrderStatus, string> = {
  PENDING: 'Pending',
  CONFIRMED: 'Confirmed',
  PACKED: 'Packing',
  SHIPPED: 'Shipped',
  DELIVERED: 'Delivered',
  CANCELLED: 'Cancelled',
};
export const ORDER_STATUSES = Object.keys(ORDER_STATUS_LABEL) as OrderStatus[];

export function orderStatusTone(status: OrderStatus): BadgeTone {
  return { PENDING: 'warning', CONFIRMED: 'info', PACKED: 'info', SHIPPED: 'info', DELIVERED: 'success', CANCELLED: 'danger' }[status] as BadgeTone;
}

export const PAYMENT_METHOD_LABEL: Record<PaymentMethod, string> = {
  CARD: 'Card',
  UPI: 'UPI',
  CASH_ON_DELIVERY: 'Cash on delivery',
  NET_BANKING: 'Net banking',
  UNKNOWN: 'Unknown',
};
export const PAYMENT_METHODS = ['CARD', 'UPI', 'CASH_ON_DELIVERY', 'NET_BANKING', 'UNKNOWN'] as PaymentMethod[];

export const PAYMENT_STATUS_LABEL: Record<PaymentStatus, string> = {
  REQUIRES_PAYMENT: 'Awaiting payment',
  SUCCEEDED: 'Paid',
  FAILED: 'Failed',
  CANCELED: 'Cancelled',
  REFUNDED: 'Refunded',
};
export const PAYMENT_STATUSES = Object.keys(PAYMENT_STATUS_LABEL) as PaymentStatus[];

export function paymentStatusTone(status: PaymentStatus | null): BadgeTone {
  if (!status) return 'neutral';
  return { REQUIRES_PAYMENT: 'warning', SUCCEEDED: 'success', FAILED: 'danger', CANCELED: 'neutral', REFUNDED: 'info' }[status] as BadgeTone;
}

export const STOCK_STATUS_LABEL: Record<StockStatus, string> = {
  IN_STOCK: 'In stock',
  LOW_STOCK: 'Low stock',
  OUT_OF_STOCK: 'Out of stock',
};
export function stockTone(status: StockStatus): BadgeTone {
  return { IN_STOCK: 'success', LOW_STOCK: 'warning', OUT_OF_STOCK: 'danger' }[status] as BadgeTone;
}

export const MOVEMENT_LABEL: Record<MovementType, string> = {
  INITIAL: 'Opening balance',
  RESTOCK: 'Restock',
  ADJUSTMENT: 'Adjustment',
  WRITE_OFF: 'Write-off',
  RESERVATION: 'Reserved by order',
  RELEASE: 'Released',
  SALE: 'Sale',
};

/** Store time: India has no daylight saving, so a fixed +05:30 offset is exact. */
export const IST = '+0530';
export const IST_DATE_TIME = 'd MMM y, h:mm a';
