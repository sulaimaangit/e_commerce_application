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
}
export interface Category {
  id: number;
  name: string;
  description: string | null;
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
