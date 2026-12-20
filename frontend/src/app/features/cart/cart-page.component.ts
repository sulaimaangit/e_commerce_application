import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Cart } from '../../core/models/api.models';
import { AuthState } from '../../core/services/auth-state.service';
import { CartService } from './cart.service';
@Component({
  selector: 'app-cart-page',
  imports: [CurrencyPipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './cart-page.component.html',
  styleUrl: './cart-page.component.scss',
})
export class CartPageComponent implements OnInit {
  private readonly service = inject(CartService);
  readonly auth = inject(AuthState);
  readonly cart = signal<Cart | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly updating = signal<number | null>(null);
  readonly clearing = signal(false);
  readonly confirmClear = signal(false);
  ngOnInit() {
    this.load();
  }
  load() {
    this.loading.set(true);
    this.service.get().subscribe({
      next: (v) => {
        this.cart.set(v);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(e.message);
        this.loading.set(false);
      },
    });
  }
  addOne(productId: number): void {
    if (this.updating() !== null) return;
    this.updating.set(productId);
    this.error.set('');
    this.service.add(productId, 1).subscribe({
      next: (cart) => {
        this.cart.set(cart);
        this.updating.set(null);
      },
      error: (error) => {
        this.error.set(error.message);
        this.updating.set(null);
      },
    });
  }
  clearCart(): void {
    if (this.clearing()) return;
    this.clearing.set(true);
    this.error.set('');
    this.service.clear().subscribe({
      next: () => {
        this.cart.set({ items: [], totalQuantity: 0, totalAmount: 0 });
        this.confirmClear.set(false);
        this.clearing.set(false);
      },
      error: (error) => {
        this.error.set(error.message);
        this.clearing.set(false);
      },
    });
  }
}
