import { describe, expect, it } from 'vitest';
import { Order } from '../../core/models/api.models';
import { canPayOnline } from './payment-rules';

const pending: Order = {
  id: 7,
  status: 'PENDING',
  totalAmount: 1500,
  paymentIntentId: 'pi_test_7',
  paymentClientSecret: 'pi_test_7_secret',
  items: [],
  createdAt: '2026-12-23T10:00:00Z',
  updatedAt: '2026-12-23T10:00:00Z',
  paymentMethod: 'CARD',
  paymentStatus: 'REQUIRES_PAYMENT',
};

describe('canPayOnline', () => {
  it('allows paying a pending order whose payment is set up and unpaid', () => {
    expect(canPayOnline(pending)).toBe(true);
    expect(canPayOnline({ ...pending, paymentStatus: null })).toBe(true);
  });

  it('refuses until the payment exists, after it is settled, and for cash on delivery', () => {
    expect(canPayOnline(null)).toBe(false);
    expect(canPayOnline({ ...pending, paymentClientSecret: null })).toBe(false);
    expect(canPayOnline({ ...pending, status: 'CONFIRMED' })).toBe(false);
    expect(canPayOnline({ ...pending, paymentStatus: 'SUCCEEDED' })).toBe(false);
    expect(canPayOnline({ ...pending, paymentMethod: 'CASH_ON_DELIVERY' })).toBe(false);
  });
});
