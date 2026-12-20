import {
  AdminOrderDetail,
  AdminOrderPage,
  AdminOrderSummary,
  InventoryDetail,
  InventoryPage,
  InventoryRow,
} from '../admin.models';

/** Plain test data shared by the admin specs. */
export const orderSummary = (over: Partial<AdminOrderSummary> = {}): AdminOrderSummary => ({
  id: 12,
  orderNumber: 'RF-000012',
  createdAt: '2026-01-10T18:40:00Z', // 11 Jan 2026, 00:10 in IST
  customerName: 'Asha Rao',
  customerEmail: 'asha@example.com',
  itemCount: 3,
  totalAmount: 125998,
  status: 'CONFIRMED',
  paymentMethod: 'UPI',
  paymentStatus: 'SUCCEEDED',
  ...over,
});

export const orderPage = (content: AdminOrderSummary[] = [orderSummary()], over: Partial<AdminOrderPage> = {}): AdminOrderPage => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages: 1,
  statusCounts: { PENDING: 4, CONFIRMED: 3, PACKED: 2, SHIPPED: 1, DELIVERED: 5, CANCELLED: 0 },
  ...over,
});

export const orderDetail = (over: Partial<AdminOrderDetail> = {}): AdminOrderDetail => ({
  id: 12,
  orderNumber: 'RF-000012',
  status: 'CONFIRMED',
  createdAt: '2026-01-10T18:40:00Z',
  updatedAt: '2026-01-10T19:00:00Z',
  customer: { name: 'Asha Rao', email: 'asha@example.com' },
  shipping: {
    recipientName: 'Asha Rao',
    phone: '+91 98765 43210',
    line1: '12 MG Road',
    line2: 'Indiranagar',
    city: 'Bengaluru',
    state: 'Karnataka',
    postalCode: '560038',
    country: 'IN',
  },
  items: [
    {
      productId: 701,
      name: 'Ryzen 7 7800X3D',
      imageUrl: 'https://img.example/cpu.png',
      brand: 'AMD',
      category: 'Processor (CPU)',
      subcategory: 'AMD',
      unitPrice: 34999,
      quantity: 1,
      lineTotal: 34999,
    },
    {
      productId: 702,
      name: 'Vengeance 32GB',
      imageUrl: null,
      brand: null,
      category: null,
      subcategory: null,
      unitPrice: 8999,
      quantity: 2,
      lineTotal: 17998,
    },
  ],
  totals: { currency: 'INR', subtotal: 52997, discount: 0, tax: 0, shipping: 0, grandTotal: 52997 },
  payment: {
    available: true,
    message: null,
    paymentId: 900,
    method: 'UPI',
    provider: 'stub',
    reference: 'pi_test_900',
    status: 'SUCCEEDED',
    paidAt: '2026-01-10T18:45:00Z',
    refundStatus: 'NONE',
    refundAmount: null,
    refundedAt: null,
  },
  timeline: [
    { from: null, to: 'PENDING', at: '2026-01-10T18:40:00Z', by: 'asha@example.com', note: 'Order placed' },
    { from: 'PENDING', to: 'CONFIRMED', at: '2026-01-10T18:45:00Z', by: 'system', note: 'Payment received' },
  ],
  allowedTransitions: ['PACKED'],
  canCancel: true,
  ...over,
});

export const stockRow = (over: Partial<InventoryRow> = {}): InventoryRow => ({
  productId: 7,
  sku: 'RF-000007',
  name: 'Vengeance 32GB',
  imageUrl: null,
  brand: 'Corsair',
  category: 'RAM',
  subcategory: 'Desktop DDR5',
  onHand: 10,
  reserved: 3,
  available: 7,
  lowStockThreshold: 5,
  status: 'IN_STOCK',
  updatedAt: '2026-01-10T18:40:00Z',
  version: 4,
  ...over,
});

export const inventoryPage = (content: InventoryRow[] = [stockRow()], over: Partial<InventoryPage> = {}): InventoryPage => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages: 1,
  summary: { totalProducts: 120, lowStock: 9, outOfStock: 4 },
  ...over,
});

export const inventoryDetail = (row: InventoryRow = stockRow(), over: Partial<InventoryDetail> = {}): InventoryDetail => ({
  stock: row,
  movements: [
    {
      id: 3,
      type: 'RESERVATION',
      onHandDelta: 0,
      reservedDelta: 3,
      onHandAfter: 10,
      reservedAfter: 3,
      reason: 'Order placed',
      note: null,
      actor: 'system',
      orderId: 55,
      at: '2026-01-11T05:00:00Z',
    },
    {
      id: 1,
      type: 'INITIAL',
      onHandDelta: 10,
      reservedDelta: 0,
      onHandAfter: 10,
      reservedAfter: 0,
      reason: 'Product created',
      note: null,
      actor: 'ops@rigforge.test',
      orderId: null,
      at: '2026-01-10T18:40:00Z',
    },
  ],
  movementsTotal: 2,
  ...over,
});
