import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { Cart } from '../../core/models/api.models';
import { AuthState } from '../../core/services/auth-state.service';
import { apiErrorMessage } from '../../core/forms/api-field-errors';
import { CartService, MAX_LINE_QUANTITY } from './cart.service';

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
  readonly maxQuantity = MAX_LINE_QUANTITY;
  readonly cart = signal<Cart | null>(null);
  readonly loading = signal(true);
  /** The cart could not be loaded at all. */
  readonly error = signal('');
  /** A change to one line failed; the cart stays on screen. */
  readonly actionError = signal('');
  readonly updating = signal<number | null>(null);
  readonly clearing = signal(false);
  readonly confirmClear = signal(false);

  ngOnInit() {
    this.load();
  }

  load() {
    this.loading.set(true);
    this.error.set('');
    this.service.get().subscribe({
      next: (v) => {
        this.cart.set(v);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(apiErrorMessage(e, 'We could not load your cart.'));
        this.loading.set(false);
      },
    });
  }

  /** Kept for the "add one" shortcut; the stepper uses {@link changeQuantity}. */
  addOne(productId: number): void {
    this.run(productId, this.service.add(productId, 1));
  }

  changeQuantity(productId: number, quantity: number): void {
    if (quantity < 1) {
      this.remove(productId);
      return;
    }
    this.run(productId, this.service.setQuantity(productId, Math.min(quantity, MAX_LINE_QUANTITY)));
  }

  remove(productId: number): void {
    this.run(productId, this.service.remove(productId));
  }

  private run(productId: number, request: Observable<Cart>): void {
    if (this.updating() !== null) return;
    this.updating.set(productId);
    this.actionError.set('');
    request.subscribe({
      next: (cart) => {
        this.cart.set(cart);
        this.updating.set(null);
      },
      error: (error) => {
        this.actionError.set(apiErrorMessage(error, 'That change could not be saved. Please try again.'));
        this.updating.set(null);
      },
    });
  }

  clearCart(): void {
    if (this.clearing()) return;
    this.clearing.set(true);
    this.actionError.set('');
    this.service.clear().subscribe({
      next: () => {
        this.cart.set({ items: [], totalQuantity: 0, totalAmount: 0 });
        this.confirmClear.set(false);
        this.clearing.set(false);
      },
      error: (error) => {
        this.actionError.set(apiErrorMessage(error, 'We could not clear your cart.'));
        this.clearing.set(false);
      },
    });
  }
}
