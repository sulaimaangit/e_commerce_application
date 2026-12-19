import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Product } from '../../core/models/api.models';
import { ProductService } from './product.service';
import { CartService } from '../cart/cart.service';
import { AuthState } from '../../core/services/auth-state.service';

@Component({
  selector: 'app-product-detail-page',
  imports: [CurrencyPipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './product-detail-page.component.html',
  styleUrl: './product-detail-page.component.scss',
})
export class ProductDetailPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly service = inject(ProductService);
  private readonly cart = inject(CartService);
  readonly auth = inject(AuthState);
  readonly product = signal<Product | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly adding = signal(false);
  readonly message = signal('');
  readonly cartError = signal('');
  readonly fallback =
    'data:image/svg+xml,%3Csvg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 600 600"%3E%3Crect width="600" height="600" fill="%23e8ece3"/%3E%3C/svg%3E';
  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    this.service.get(id).subscribe({
      next: (value) => {
        this.product.set(value);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(e.message);
        this.loading.set(false);
      },
    });
  }
  addToCart(productId: number): void {
    if (this.adding()) return;
    this.adding.set(true);
    this.message.set('');
    this.cartError.set('');
    this.cart.add(productId, 1).subscribe({
      next: () => {
        this.adding.set(false);
        this.message.set('Added to your cart.');
      },
      error: (error) => {
        this.adding.set(false);
        this.cartError.set(error.message);
      },
    });
  }
}
