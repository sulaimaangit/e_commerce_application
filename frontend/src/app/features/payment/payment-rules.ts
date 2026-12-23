import { Order } from '../../core/models/api.models';

/**
 * Whether the customer can pay this order online now: it is still pending, the backend has set up a payment
 * for it, that payment is not finished, and the customer did not choose cash on delivery.
 */
export function canPayOnline(order: Order | null | undefined): boolean {
  if (!order || order.status !== 'PENDING' || !order.paymentClientSecret) return false;
  if (order.paymentMethod === 'CASH_ON_DELIVERY') return false;
  return order.paymentStatus == null || order.paymentStatus === 'REQUIRES_PAYMENT';
}
