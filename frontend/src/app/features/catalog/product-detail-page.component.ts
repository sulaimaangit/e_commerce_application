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
  template: `<section class="container detail">
    <a class="back" routerLink="/catalog">← Back to the collection</a>
    @if (loading()) {
      <div class="loading">Loading this piece…</div>
    } @else if (error()) {
      <div class="loading">
        <h1>Piece not found</h1>
        <p>{{ error() }}</p>
      </div>
    } @else if (product(); as item) {
      <div class="product">
        <div class="photo">
          <img
            [src]="item.imageUrl || fallback"
            [alt]="item.name"
            width="720"
            height="720"
            fetchpriority="high"
            decoding="async"
          />
        </div>
        <div class="copy">
          <span class="eyebrow">{{ item.brand }} · {{ item.category }}</span>
          <h1>{{ item.name }}</h1>
          <strong class="price">{{ item.price | currency: 'USD' : 'symbol' : '1.2-2' }}</strong>
          <p>
            {{
              item.description ||
                'A thoughtful everyday piece, chosen for its quality and usefulness.'
            }}
          </p>
          <p class="stock" [class.out]="item.stockQuantity < 1">
            {{ item.stockQuantity > 0 ? 'In stock and ready to ship' : 'Currently unavailable' }}
          </p>
          @if (auth.isAuthenticated()) {
            <button
              class="button"
              [disabled]="item.stockQuantity < 1 || adding()"
              (click)="addToCart(item.id)"
            >
              {{ adding() ? 'Adding…' : item.stockQuantity > 0 ? 'Add to cart' : 'Out of stock' }}
            </button>
          } @else {
            <a
              class="button"
              [routerLink]="['/auth/login']"
              [queryParams]="{ returnUrl: '/catalog/' + item.id }"
              >Sign in to add to cart</a
            >
          }
          @if (message()) {
            <p class="cart-message" role="status">{{ message() }}</p>
          }
          @if (cartError()) {
            <p class="error-text" role="alert">{{ cartError() }}</p>
          }
          <dl>
            <div>
              <dt>Category</dt>
              <dd>
                {{ item.category }}<span>{{ item.subCategory }}</span>
              </dd>
            </div>
            <div>
              <dt>Brand</dt>
              <dd>{{ item.brand }}</dd>
            </div>
          </dl>
        </div>
      </div>
    }
  </section>`,
  styles: [
    `
      .detail {
        padding-block: 1.5rem;
      }
      .back {
        display: inline-block;
        color: var(--brand);
        font-weight: 700;
        text-decoration: none;
        font-size: 0.9rem;
        margin-bottom: 1.3rem;
      }
      .product {
        display: grid;
        gap: 2rem;
      }
      .photo {
        overflow: hidden;
        border-radius: 1.3rem;
        background: #e8ece3;
        aspect-ratio: 1;
      }
      .photo img {
        width: 100%;
        height: 100%;
        object-fit: cover;
      }
      .copy {
        padding-block: 0.5rem;
      }
      .copy h1 {
        font-size: clamp(2rem, 8vw, 3.6rem);
        line-height: 1;
        letter-spacing: -0.06em;
        margin: 0.8rem 0;
      }
      .price {
        font-size: 1.25rem;
      }
      .copy p {
        line-height: 1.7;
        color: var(--muted);
      }
      .stock {
        font-size: 0.85rem;
        color: var(--brand) !important;
        font-weight: 700;
      }
      .stock.out {
        color: var(--danger) !important;
      }
      .cart-message {
        color: var(--brand) !important;
        font-weight: 700;
      }
      dl {
        border-top: 1px solid var(--line);
        margin-top: 2rem;
      }
      dl div {
        display: flex;
        justify-content: space-between;
        border-bottom: 1px solid var(--line);
        padding: 0.8rem 0;
        font-size: 0.88rem;
      }
      dt {
        color: var(--muted);
      }
      dd {
        margin: 0;
        text-align: right;
      }
      dd span {
        display: block;
        color: var(--muted);
      }
      .loading {
        padding: 5rem 0;
        color: var(--muted);
      }
      @media (min-width: 700px) {
        .detail {
          padding-block: 2.5rem;
        }
        .product {
          grid-template-columns: 1.1fr 0.9fr;
          gap: 4rem;
          align-items: center;
        }
        .photo {
          aspect-ratio: 0.95;
        }
        .copy {
          padding-inline: 1rem;
        }
      }
    `,
  ],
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
