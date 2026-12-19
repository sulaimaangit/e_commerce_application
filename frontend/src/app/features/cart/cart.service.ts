import { Injectable, inject } from '@angular/core';
import { ApiClient } from '../../core/services/api-client.service';
import { Cart } from '../../core/models/api.models';
@Injectable({ providedIn: 'root' })
export class CartService {
  private readonly api = inject(ApiClient);
  get() {
    return this.api.get<Cart>('/cart');
  }
  add(productId: number, quantity: number) {
    return this.api.post<Cart>('/cart/items', { productId, quantity });
  }
  clear() {
    return this.api.delete<void>('/cart');
  }
  // TODO(phase-2): guest cart storage/merge requires a defined merge workflow.
}
