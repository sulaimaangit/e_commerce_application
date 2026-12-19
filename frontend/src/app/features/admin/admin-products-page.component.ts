import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Product } from '../../core/models/api.models';
import { ProductService } from '../catalog/product.service';

@Component({
  selector: 'app-admin-products-page',
  imports: [CurrencyPipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page">
    <div class="head">
      <div>
        <span class="eyebrow">Catalog</span>
        <h1>Products</h1>
      </div>
      <a class="button" routerLink="/admin/products/new">Add product</a>
    </div>
    @if (loading()) {
      <p>Loading products…</p>
    } @else if (error()) {
      <p class="error-text">{{ error() }}</p>
    } @else if (!products().length) {
      <p>No products found.</p>
    } @else {
      @for (product of products(); track product.id) {
        <article class="surface row">
          <div>
            <strong>{{ product.name }}</strong
            ><small>{{ product.category }} · {{ product.stockQuantity }} in stock</small>
          </div>
          <strong>{{ product.price | currency: 'USD' }}</strong>
        </article>
      }
    }
  </section>`,
  styles: [
    `
      .page {
        padding-block: 3rem;
        max-width: 56rem;
      }
      .head {
        display: flex;
        justify-content: space-between;
        align-items: center;
        gap: 1rem;
      }
      .page h1 {
        font-size: 2.7rem;
        letter-spacing: -0.06em;
      }
      .row {
        display: flex;
        justify-content: space-between;
        align-items: center;
        margin: 0.7rem 0;
        padding: 1rem;
      }
      .row small {
        display: block;
        color: var(--muted);
        margin-top: 0.35rem;
      }
    `,
  ],
})
export class AdminProductsPageComponent implements OnInit {
  private readonly service = inject(ProductService);
  readonly products = signal<Product[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  ngOnInit(): void {
    this.service.search('', 0, 12).subscribe({
      next: (page) => {
        this.products.set(page.content);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(error.message);
        this.loading.set(false);
      },
    });
  }
}
