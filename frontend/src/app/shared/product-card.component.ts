import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Product } from '../core/models/api.models';

@Component({
  selector: 'app-product-card',
  imports: [RouterLink, CurrencyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<a class="card" [routerLink]="['/catalog', product().id]"
    ><div class="image">
      <img
        [src]="product().imageUrl || fallback"
        [alt]="product().name"
        width="360"
        height="320"
        [attr.loading]="priority() ? 'eager' : 'lazy'"
        [attr.fetchpriority]="priority() ? 'high' : 'auto'"
        decoding="async"
      /><span class="tag">{{ product().category }}</span>
    </div>
    <div class="details">
      <span class="brand">{{ product().brand }}</span>
      <h3>{{ product().name }}</h3>
      <div class="price-row">
        <strong>{{ product().price | currency: 'USD' : 'symbol' : '1.2-2' }}</strong
        ><span>{{ product().stockQuantity > 0 ? 'In stock' : 'Out of stock' }}</span>
      </div>
    </div></a
  >`,
  styles: [
    `
      .card {
        display: block;
        overflow: hidden;
        border: 1px solid var(--line);
        border-radius: var(--radius);
        background: var(--surface);
        text-decoration: none;
        transition:
          transform 0.18s ease,
          box-shadow 0.18s ease;
      }
      .card:hover {
        transform: translateY(-2px);
        box-shadow: 0 10px 30px #20352612;
      }
      .image {
        position: relative;
        aspect-ratio: 1.12;
        background: #edf0e8;
      }
      .image img {
        width: 100%;
        height: 100%;
        object-fit: cover;
      }
      .tag {
        position: absolute;
        left: 0.8rem;
        top: 0.8rem;
        border-radius: 999px;
        background: #fff;
        color: var(--brand);
        padding: 0.35rem 0.65rem;
        font-size: 0.72rem;
        font-weight: 750;
      }
      .details {
        padding: 1rem;
      }
      .brand {
        font-size: 0.73rem;
        text-transform: uppercase;
        letter-spacing: 0.1em;
        color: var(--muted);
      }
      h3 {
        font-size: 1rem;
        margin: 0.35rem 0 0.8rem;
      }
      .price-row {
        display: flex;
        align-items: center;
        justify-content: space-between;
        font-size: 0.83rem;
      }
      .price-row span {
        color: var(--muted);
      }
    `,
  ],
})
export class ProductCardComponent {
  readonly product = input.required<Product>();
  readonly priority = input(false);
  readonly fallback =
    'data:image/svg+xml,%3Csvg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 360 320"%3E%3Crect width="360" height="320" fill="%23e8ece3"/%3E%3C/svg%3E';
}
