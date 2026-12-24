export interface InventoryStock {
  productId: number;
  availableQuantity: number;
  reservedQuantity: number;
  totalQuantity: number;
}

export interface SalesReport {
  currency: string;
  completedOrderCount: number;
  grossRevenue: number;
  cancelledOrderCount: number;
}

export interface ProductCreateRequest {
  name: string;
  description: string;
  price: number;
  stockQuantity: number;
  brandId: number;
  categoryId: number;
  subcategoryId: number | null;
  imageUrl: string;
  /** Extra gallery images after imageUrl. */
  images?: string[];
  specs?: { label: string; value: string }[];
}

export type OrderStatus =
  'PENDING' | 'CONFIRMED' | 'PACKED' | 'SHIPPED' | 'DELIVERED' | 'CANCELLED';

export type PaymentMethod = 'CARD' | 'UPI' | 'CASH_ON_DELIVERY' | 'NET_BANKING' | 'UNKNOWN';
export type PaymentStatus = 'REQUIRES_PAYMENT' | 'SUCCEEDED' | 'FAILED' | 'CANCELED' | 'REFUNDED';

export interface AdminOrderSummary {
  id: number;
  orderNumber: string;
  createdAt: string;
  customerName: string | null;
  customerEmail: string;
  itemCount: number;
  totalAmount: number;
  status: OrderStatus;
  paymentMethod: PaymentMethod;
  paymentStatus: PaymentStatus | null;
}

export interface AdminOrderPage {
  content: AdminOrderSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  statusCounts: Record<OrderStatus, number>;
}

export type OrderSort = 'created_desc' | 'created_asc' | 'total_desc' | 'total_asc';

export interface AdminOrderQuery {
  status?: OrderStatus;
  paymentMethod?: PaymentMethod;
  paymentStatus?: PaymentStatus;
  from?: string;
  to?: string;
  q?: string;
  sort?: OrderSort;
  page?: number;
}

export interface AdminOrderDetail {
  id: number;
  orderNumber: string;
  status: OrderStatus;
  createdAt: string;
  updatedAt: string;
  customer: { name: string | null; email: string };
  shipping: {
    recipientName: string;
    phone: string;
    line1: string;
    line2: string | null;
    city: string;
    state: string;
    postalCode: string;
    country: string;
  } | null;
  items: {
    productId: number;
    name: string;
    imageUrl: string | null;
    brand: string | null;
    category: string | null;
    subcategory: string | null;
    unitPrice: number;
    quantity: number;
    lineTotal: number;
  }[];
  totals: { currency: string; subtotal: number; discount: number; tax: number; shipping: number; grandTotal: number };
  payment: {
    available: boolean;
    message: string | null;
    paymentId: number | null;
    method: PaymentMethod;
    provider: string | null;
    reference: string | null;
    status: PaymentStatus | null;
    paidAt: string | null;
    refundStatus: string;
    refundAmount: number | null;
    refundedAt: string | null;
  };
  timeline: { from: OrderStatus | null; to: OrderStatus; at: string; by: string; note: string | null }[];
  allowedTransitions: OrderStatus[];
  canCancel: boolean;
}

export type StockStatus = 'IN_STOCK' | 'LOW_STOCK' | 'OUT_OF_STOCK';
export type StockChange = 'RESTOCK' | 'ADJUSTMENT' | 'WRITE_OFF';
export type MovementType = StockChange | 'INITIAL' | 'RESERVATION' | 'RELEASE' | 'SALE';

export interface InventoryRow {
  productId: number;
  sku: string;
  name: string;
  imageUrl: string | null;
  brand: string;
  category: string;
  subcategory: string | null;
  onHand: number;
  reserved: number;
  available: number;
  lowStockThreshold: number;
  status: StockStatus;
  updatedAt: string;
  version: number;
}

export interface InventoryPage {
  content: InventoryRow[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  summary: { totalProducts: number; lowStock: number; outOfStock: number };
}

export type InventorySort =
  | 'name_asc'
  | 'name_desc'
  | 'available_asc'
  | 'available_desc'
  | 'updated_desc'
  | 'updated_asc';

export interface InventoryQuery {
  q?: string;
  brandId?: number;
  categoryId?: number;
  subcategoryId?: number;
  status?: StockStatus;
  sort?: InventorySort;
  page?: number;
}

export interface StockMovement {
  id: number;
  type: MovementType;
  onHandDelta: number;
  reservedDelta: number;
  onHandAfter: number;
  reservedAfter: number;
  reason: string | null;
  note: string | null;
  actor: string;
  orderId: number | null;
  at: string;
}

export interface InventoryDetail {
  stock: InventoryRow;
  movements: StockMovement[];
  movementsTotal: number;
}

export interface AdjustmentInput {
  type: StockChange;
  quantity: number;
  reason: string;
  note?: string;
  expectedVersion: number;
}
