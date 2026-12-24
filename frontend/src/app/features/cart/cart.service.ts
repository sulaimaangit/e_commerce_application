import { Injectable, inject, signal } from '@angular/core';
import { Observable, catchError, concatMap, forkJoin, from, map, of, toArray, tap } from 'rxjs';
import { ApiClient } from '../../core/services/api-client.service';
import { AuthState } from '../../core/services/auth-state.service';
import { Cart, Product } from '../../core/models/api.models';

export interface GuestCartItem {
  productId: number;
  quantity: number;
}

const GUEST_CART_KEY = 'ecommerce.guest-cart.v1';
/** Same limit as the order service enforces per cart line. */
export const MAX_LINE_QUANTITY = 100;

@Injectable({ providedIn: 'root' })
export class CartService {
  private readonly api = inject(ApiClient);
  private readonly auth = inject(AuthState);
  private readonly countState = signal(0);
  /** Units in the cart, for the header badge. Kept current by every cart call made through this service. */
  readonly count = this.countState.asReadonly();

  get() {
    if (!this.auth.isAuthenticated()) return this.named(this.guestCartSnapshot()).pipe(tap((cart) => this.track(cart)));
    return this.api.get<Cart>('/cart').pipe(tap((cart) => this.track(cart)));
  }

  /** Re-reads the cart only to update the count; failures leave the count as it was. */
  refreshCount(): void {
    this.get().pipe(catchError(() => of(null))).subscribe();
  }

  add(productId: number, quantity: number) {
    if (!this.auth.isAuthenticated()) {
      const items = this.readGuestCart();
      const existing = items.find((item) => item.productId === productId);
      if (existing) existing.quantity += quantity;
      else items.push({ productId, quantity });
      return this.named(this.saveGuest(items));
    }
    return this.api.post<Cart>('/cart/items', { productId, quantity }).pipe(tap((cart) => this.track(cart)));
  }

  /** Replaces one line's quantity (1 to {@link MAX_LINE_QUANTITY}). */
  setQuantity(productId: number, quantity: number) {
    if (!this.auth.isAuthenticated()) {
      const items = this.readGuestCart().map((item) =>
        item.productId === productId ? { ...item, quantity } : item,
      );
      return this.named(this.saveGuest(items));
    }
    return this.api
      .put<Cart>(`/cart/items/${productId}`, { quantity })
      .pipe(tap((cart) => this.track(cart)));
  }

  /** Takes one product out of the cart. */
  remove(productId: number) {
    if (!this.auth.isAuthenticated()) {
      return this.named(this.saveGuest(this.readGuestCart().filter((item) => item.productId !== productId)));
    }
    return this.api.delete<Cart>(`/cart/items/${productId}`).pipe(tap((cart) => this.track(cart)));
  }

  /**
   * A guest cart only stores ids, so look the names up (the GET cache makes repeats free).
   * A product that cannot be loaded keeps its placeholder name rather than failing the cart.
   */
  private named(cart: Cart): Observable<Cart> {
    if (!cart.items.length) return of(cart);
    return forkJoin(
      cart.items.map((item) =>
        this.api.get<Product>(`/products/${item.productId}`).pipe(
          map((product) => ({ ...item, productName: product.name })),
          catchError(() => of(item)),
        ),
      ),
    ).pipe(map((items) => ({ ...cart, items })));
  }

  private saveGuest(items: GuestCartItem[]): Cart {
    this.writeGuestCart(items);
    const cart = this.toCart(items);
    this.track(cart);
    return cart;
  }

  clear() {
    if (!this.auth.isAuthenticated()) {
      this.clearGuestCart();
      this.countState.set(0);
      return of(undefined);
    }
    return this.api.delete<void>('/cart').pipe(tap(() => this.countState.set(0)));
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
      tap(() => {
        this.clearGuestCart();
        this.refreshCount();
      }),
      map((results) => results.filter((merged) => !merged).length),
    );
  }

  private track(cart: Cart | null | undefined): void {
    if (cart) this.countState.set(cart.totalQuantity ?? cart.items.reduce((sum, item) => sum + item.quantity, 0));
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
