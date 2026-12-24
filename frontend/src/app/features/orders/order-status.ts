/** Customer-facing words for order statuses, shared by the order list and the order page. */
export const ORDER_STEPS = ['PENDING', 'CONFIRMED', 'PACKED', 'SHIPPED', 'DELIVERED'] as const;

const LABELS: Record<string, { title: string; step: string; detail: string }> = {
  PENDING: { title: 'Order placed', step: 'Placed', detail: 'We have your order and are confirming stock and payment.' },
  CONFIRMED: { title: 'Confirmed', step: 'Confirmed', detail: 'Your order is confirmed and waiting to be packed.' },
  PACKED: { title: 'Packed', step: 'Packed', detail: 'Your parts are packed and ready to ship.' },
  SHIPPED: { title: 'Shipped', step: 'Shipped', detail: 'Your order is on its way.' },
  DELIVERED: { title: 'Delivered', step: 'Delivered', detail: 'Your order has been delivered. Enjoy the build!' },
  CANCELLED: { title: 'Cancelled', step: 'Cancelled', detail: 'This order was cancelled. Any payment taken is refunded.' },
};

export function statusTitle(status: string | null | undefined): string {
  return LABELS[status ?? '']?.title ?? status ?? '';
}
export function statusStep(status: string): string {
  return LABELS[status]?.step ?? status;
}
export function statusDetail(status: string | null | undefined): string {
  return LABELS[status ?? '']?.detail ?? '';
}
/** Delivered and cancelled orders do not change any more, so there is nothing to refresh. */
export function isFinal(status: string | null | undefined): boolean {
  return status === 'DELIVERED' || status === 'CANCELLED';
}
