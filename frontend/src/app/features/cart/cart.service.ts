import { Injectable, inject } from '@angular/core';
import { catchError, concatMap, from, map, of, toArray, tap } from 'rxjs';
import { ApiClient } from '../../core/services/api-client.service';
import { AuthState } from '../../core/services/auth-state.service';
import { Cart } from '../../core/models/api.models';

export interface GuestCartItem {
  productId: number;
  quantity: number;
}

const GUEST_CART_KEY = 'ecommerce.guest-cart.v1';

@Injectable({ providedIn: 'root' })
export class CartService {
  private readonly api = inject(ApiClient);
  private readonly auth = inject(AuthState);

  get() {
    if (!this.auth.isAuthenticated()) return of(this.guestCartSnapshot());
    return this.api.get<Cart>('/cart');
  }

  add(productId: number, quantity: number) {
    if (!this.auth.isAuthenticated()) {
      const items = this.readGuestCart();
      const existing = items.find((item) => item.productId === productId);
      if (existing) existing.quantity += quantity;
      else items.push({ productId, quantity });
      this.writeGuestCart(items);
      return of(this.toCart(items));
    }
    return this.api.post<Cart>('/cart/items', { productId, quantity });
  }

  clear() {
    if (!this.auth.isAuthenticated()) {
      this.clearGuestCart();
      return of(undefined);
    }
    return this.api.delete<void>('/cart');
  }

  mergeGuestCart() {
    const items = this.readGuestCart();
    if (!this.auth.isAuthenticated() || items.length === 0) return of(0);

    return from(items).pipe(
      concatMap((item) =>
        this.api.post<Cart>('/cart/items', item).pipe(
          map(() => true),
          catchError(() => of(false)),
        ),
      ),
      toArray(),
      tap(() => this.clearGuestCart()),
      map((results) => results.filter((merged) => !merged).length),
    );
  }

  private guestCartSnapshot(): Cart {
    return this.toCart(this.readGuestCart());
  }

  private toCart(items: GuestCartItem[]): Cart {
    return {
      items: items.map(({ productId, quantity }) => ({
        productId,
        productName: `Product #${productId}`,
        quantity,
        unitPrice: 0,
        lineTotal: 0,
      })),
      totalQuantity: items.reduce((total, item) => total + item.quantity, 0),
      totalAmount: 0,
    };
  }

  private readGuestCart(): GuestCartItem[] {
    const raw = localStorage.getItem(GUEST_CART_KEY);
    if (!raw) return [];
    const parsed: unknown = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return parsed.filter(
      (item): item is GuestCartItem =>
        typeof item === 'object' &&
        item !== null &&
        'productId' in item &&
        typeof item.productId === 'number' &&
        Number.isSafeInteger(item.productId) &&
        item.productId > 0 &&
        'quantity' in item &&
        typeof item.quantity === 'number' &&
        Number.isSafeInteger(item.quantity) &&
        item.quantity > 0,
    );
  }

  private writeGuestCart(items: GuestCartItem[]): void {
    const stored = items.map(({ productId, quantity }) => ({ productId, quantity }));
    localStorage.setItem(GUEST_CART_KEY, JSON.stringify(stored));
  }

  private clearGuestCart(): void {
    localStorage.removeItem(GUEST_CART_KEY);
  }
}
