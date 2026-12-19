import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { debounceTime, distinctUntilChanged, startWith, switchMap, catchError, of } from 'rxjs';
import { Product, Page } from '../../core/models/api.models';
import { ProductService } from './product.service';
import { ProductCardComponent } from '../../shared/product-card.component';

@Component({
  selector: 'app-product-list-page',
  imports: [ReactiveFormsModule, RouterLink, ProductCardComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container catalog">
    <div class="crumb"><a routerLink="/">Home</a> / Shop</div>
    <div class="intro">
      <div>
        <span class="eyebrow">The good stuff</span>
        <h1>Shop the collection</h1>
        <p>Everyday objects, chosen with care and made to last.</p>
      </div>
      <span class="count">{{ total() }} pieces</span>
    </div>
    <div class="toolbar">
      <label class="search"
        ><span class="sr-only">Search products</span
        ><svg viewBox="0 0 24 24" aria-hidden="true">
          <circle cx="10.8" cy="10.8" r="6.8" />
          <path d="m16 16 5 5" /></svg
        ><input [formControl]="search" placeholder="Search the collection" type="search" /></label
      ><select
        aria-label="Sort products"
        [value]="sort()"
        (change)="setSort($any($event.target).value)"
      >
        <option value="name">Name A–Z</option>
        <option value="price-asc">Price: low to high</option>
        <option value="price-desc">Price: high to low</option>
      </select>
    </div>
    @if (loading()) {
      <div class="grid">
        @for (n of [1, 2, 3, 4, 5, 6]; track n) {
          <div class="skeleton"></div>
        }
      </div>
    } @else if (error()) {
      <div class="empty">
        <h2>We couldn't load the collection.</h2>
        <p>{{ error() }}</p>
        <button class="button" (click)="load()">Try again</button>
      </div>
    } @else if (!products().length) {
      <div class="empty">
        <h2>No pieces found</h2>
        <p>Try another search, or browse everything.</p>
        <button class="button button-secondary" (click)="search.setValue('')">Clear search</button>
      </div>
    } @else {
      <div class="grid">
        @for (product of products(); track product.id) {
          <app-product-card [product]="product" />
        }
      </div>
      <nav class="pagination" aria-label="Product pages">
        <button class="button button-secondary" [disabled]="page() <= 0" (click)="go(page() - 1)">
          ← Previous</button
        ><span>Page {{ page() + 1 }} of {{ pages() }}</span
        ><button
          class="button button-secondary"
          [disabled]="page() + 1 >= pages()"
          (click)="go(page() + 1)"
        >
          Next →
        </button>
      </nav>
    }
  </section>`,
  styles: [
    `
      .catalog {
        padding-block: 1.5rem;
      }
      .crumb {
        font-size: 0.82rem;
        color: var(--muted);
      }
      .crumb a {
        text-decoration: none;
      }
      .intro {
        display: flex;
        align-items: end;
        justify-content: space-between;
        gap: 1rem;
        margin: 2rem 0 1.5rem;
      }
      .intro h1 {
        font-size: clamp(2rem, 7vw, 3rem);
        letter-spacing: -0.06em;
        margin: 0.4rem 0;
      }
      .intro p {
        color: var(--muted);
        margin: 0;
      }
      .count {
        color: var(--muted);
        font-size: 0.85rem;
        white-space: nowrap;
      }
      .toolbar {
        display: flex;
        gap: 0.7rem;
        margin-bottom: 1.2rem;
      }
      .search {
        display: flex;
        align-items: center;
        gap: 0.6rem;
        flex: 1;
        border: 1px solid var(--line);
        border-radius: 0.7rem;
        padding-inline: 0.8rem;
        background: white;
      }
      .search svg {
        width: 1.2rem;
        fill: none;
        stroke: #738075;
        stroke-width: 1.8;
      }
      .search input {
        width: 100%;
        min-height: 2.8rem;
        border: 0;
        outline: 0;
        background: transparent;
      }
      .toolbar select {
        border: 1px solid var(--line);
        border-radius: 0.7rem;
        background: #fff;
        padding: 0 0.65rem;
        max-width: 8rem;
      }
      .grid {
        display: grid;
        grid-template-columns: repeat(2, minmax(0, 1fr));
        gap: 0.8rem;
      }
      .skeleton {
        height: 17rem;
        border-radius: var(--radius);
        background: linear-gradient(100deg, #e9ece6 20%, #f4f5f2 40%, #e9ece6 60%);
        background-size: 200% 100%;
        animation: shimmer 1.4s infinite;
      }
      .empty {
        text-align: center;
        padding: 4rem 1rem;
        color: var(--muted);
      }
      .empty h2 {
        color: var(--ink);
      }
      .pagination {
        display: flex;
        justify-content: center;
        align-items: center;
        gap: 1rem;
        margin-top: 2rem;
        font-size: 0.85rem;
      }
      .pagination .button {
        font-size: 0.8rem;
        padding: 0.5rem 0.8rem;
      }
      .sr-only {
        position: absolute;
        width: 1px;
        height: 1px;
        padding: 0;
        margin: -1px;
        overflow: hidden;
        clip: rect(0, 0, 0, 0);
        white-space: nowrap;
        border: 0;
      }
      @keyframes shimmer {
        to {
          background-position-x: -200%;
        }
      }
      @media (min-width: 700px) {
        .catalog {
          padding-block: 2.5rem;
        }
        .grid {
          grid-template-columns: repeat(4, minmax(0, 1fr));
          gap: 1rem;
        }
        .skeleton {
          height: 22rem;
        }
        .toolbar select {
          max-width: none;
          padding-inline: 1rem;
        }
      }
    `,
  ],
})
export class ProductListPageComponent implements OnInit {
  private readonly service = inject(ProductService);
  readonly search = new FormControl('', { nonNullable: true });
  readonly products = signal<Product[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly page = signal(0);
  readonly pages = signal(1);
  readonly total = signal(0);
  readonly sort = signal('name');
  ngOnInit(): void {
    this.search.valueChanges
      .pipe(
        startWith(this.search.value),
        debounceTime(300),
        distinctUntilChanged(),
        switchMap((term) => {
          this.page.set(0);
          return this.fetch(term);
        }),
      )
      .subscribe((result) => this.apply(result));
  }
  setSort(value: string): void {
    this.sort.set(value);
    this.load();
  }
  go(page: number): void {
    this.page.set(page);
    this.load();
  }
  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.fetch(this.search.value).subscribe((result) => this.apply(result));
  }
  private fetch(term: string) {
    this.loading.set(true);
    this.error.set('');
    const [sortBy, direction] = this.sort().split('-');
    return this.service.search(term, this.page(), 12, sortBy, direction ?? 'asc').pipe(
      catchError((error) => {
        this.error.set(error.message);
        return of(null);
      }),
    );
  }
  private apply(result: Page<Product> | null): void {
    this.loading.set(false);
    if (!result) {
      this.products.set([]);
      return;
    }
    this.products.set(result.content);
    this.page.set(result.page);
    this.pages.set(Math.max(result.totalPages, 1));
    this.total.set(result.totalElements);
  }
}
