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
}

export type OrderStatus =
  'PENDING' | 'CONFIRMED' | 'PACKED' | 'SHIPPED' | 'DELIVERED' | 'CANCELLED';
