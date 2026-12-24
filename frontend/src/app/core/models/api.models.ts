export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
export interface Product {
  id: number;
  name: string;
  description: string | null;
  price: number;
  stockQuantity: number;
  brand: string;
  category: string;
  subCategory: string | null;
  imageUrl: string | null;
  brandId: number;
  categoryId: number;
  subcategoryId: number | null;
  sku?: string;
  /** Extra gallery images after imageUrl; only the single-product read includes them. */
  images?: string[];
  /** Specification rows; only the single-product read includes them. */
  specs?: { label: string; value: string }[];
}
export interface Brand {
  id: number;
  name: string;
  slug: string;
  active: boolean;
}
export interface Subcategory {
  id: number;
  categoryId: number;
  name: string;
  slug: string;
  displayOrder: number;
  active: boolean;
}
export interface Category {
  id: number;
  name: string;
  slug: string;
  description: string | null;
  displayOrder: number;
  active: boolean;
  subcategories: Subcategory[];
}
export interface Facet {
  id: number;
  name: string;
  count: number;
}
export interface SubcategoryFacet extends Facet {
  categoryId: number;
}
export interface ProductFacets {
  brands: Facet[];
  categories: Facet[];
  subcategories: SubcategoryFacet[];
  minPrice: number | null;
  maxPrice: number | null;
}
export type ProductSort = 'name' | 'price_asc' | 'price_desc' | 'newest';
/** Everything the catalog can be filtered by; mirrored one-to-one in the page URL. */
export interface ProductQuery {
  categoryId?: number;
  subcategoryId?: number;
  brandIds?: number[];
  minPrice?: number;
  maxPrice?: number;
  inStock?: boolean;
  q?: string;
  sort?: ProductSort;
  page?: number;
  size?: number;
}
export interface AuthResult {
  id: number;
  name: string;
  email: string;
  token: string;
  refreshToken?: string;
}
export interface RegisterPayload {
  name: string;
  email: string;
  password: string;
}
export interface LoginPayload {
  email: string;
  password: string;
}
export type CheckoutPaymentMethod = 'CARD' | 'UPI' | 'NET_BANKING' | 'CASH_ON_DELIVERY';
export interface ShippingAddressInput {
  recipientName: string;
  phone: string;
  line1: string;
  line2?: string;
  city: string;
  state: string;
  postalCode: string;
  country: string;
}
/** Optional extras sent with an order; older clients send none and get a card order without an address. */
export interface CheckoutDetails {
  paymentMethod?: CheckoutPaymentMethod;
  shippingAddress?: ShippingAddressInput;
}
export interface OrderItemInput {
  productId: number;
  quantity: number;
}
export interface Order {
  id: number;
  status: string;
  totalAmount: number;
  paymentIntentId: string | null;
  paymentClientSecret: string | null;
  items: {
    productId: number;
    productName: string;
    quantity: number;
    unitPrice: number;
    lineTotal: number;
  }[];
  createdAt: string;
  updatedAt: string;
  /** Status history, oldest first. Only the single-order read includes it. */
  timeline?: { status: string; at: string; note: string | null }[];
  /** CARD, UPI, NET_BANKING or CASH_ON_DELIVERY (UNKNOWN on legacy rows). */
  paymentMethod?: string | null;
  /** REQUIRES_PAYMENT, SUCCEEDED, FAILED, CANCELED or REFUNDED; null before payment is set up. */
  paymentStatus?: string | null;
}
export interface Cart {
  items: {
    productId: number;
    productName: string;
    quantity: number;
    unitPrice: number;
    lineTotal: number;
  }[];
  totalQuantity: number;
  totalAmount: number;
}
export interface Payment {
  id: number;
  orderId: number;
  amount: number;
  currency: string;
  status: string;
  gatewayIntentId: string | null;
  clientSecret: string | null;
  createdAt: string;
  paymentMethod?: string | null;
  paidAt?: string | null;
}
export interface ApiError {
  timestamp?: string;
  status: number;
  code?: string;
  message: string;
  path?: string;
  traceId?: string;
  fieldErrors: { field: string; message: string }[];
}
