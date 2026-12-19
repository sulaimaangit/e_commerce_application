import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { Cart } from '../../core/models/api.models';
import { CartService } from '../cart/cart.service';
import { OrderService } from '../orders/order.service';

@Component({
  selector: 'app-checkout-page',
  imports: [RouterLink, CurrencyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './checkout-page.component.html',
  styleUrl: './checkout-page.component.scss',
})
export class CheckoutPageComponent implements OnInit {
  private readonly cartService = inject(CartService);
  private readonly orders = inject(OrderService);
  private readonly router = inject(Router);
  readonly cart = signal<Cart | null>(null);
  readonly loading = signal(true);
  readonly pending = signal(false);
  readonly error = signal('');
  ngOnInit(): void {
    this.cartService.get().subscribe({
      next: (cart) => {
        this.cart.set(cart);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(error.message);
        this.loading.set(false);
      },
    });
  }
  placeOrder(): void {
    const cart = this.cart();
    if (!cart?.items.length || this.pending()) return;
    this.pending.set(true);
    this.orders
      .create(cart.items.map((item) => ({ productId: item.productId, quantity: item.quantity })))
      .subscribe({
        next: (order) => {
          this.pending.set(false);
          void this.router.navigate(['/checkout/confirmation', order.id]);
        },
        error: (error) => {
          this.error.set(error.message);
          this.pending.set(false);
        },
      });
  }
}
