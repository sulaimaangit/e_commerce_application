import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { catchError, map, of, switchMap, tap } from 'rxjs';
import { Product } from '../../core/models/api.models';
import { ProductService } from './product.service';
import { CartService } from '../cart/cart.service';
import { ProductCardComponent } from '../../shared/product-card.component';
import { categoryIcon } from '../../shared/category-icons';
import { SeoService } from '../../core/services/seo.service';

/** At or below this many units the page says how many are left (the real count, never an invented one). */
export const LOW_STOCK = 5;
const RELATED_COUNT = 4;

@Component({
  selector: 'app-product-detail-page',
  imports: [CurrencyPipe, RouterLink, ProductCardComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './product-detail-page.component.html',
  styleUrl: './product-detail-page.component.scss',
})
export class ProductDetailPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly service = inject(ProductService);
  private readonly cart = inject(CartService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly seo = inject(SeoService);
  readonly product = signal<Product | null>(null);
  readonly related = signal<Product[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly adding = signal(false);
  readonly message = signal('');
  readonly cartError = signal('');
  readonly selected = signal(0);
  /** Image addresses that failed to load; they drop out of the gallery. */
  private readonly broken = signal<ReadonlySet<string>>(new Set());

  /** Main image first, then the extra gallery images, without duplicates or broken ones. */
  readonly gallery = computed(() => {
    const item = this.product();
    if (!item) return [];
    const urls = [item.imageUrl, ...(item.images ?? [])].filter((url): url is string => !!url);
    return [...new Set(urls)].filter((url) => !this.broken().has(url));
  });
  readonly current = computed(() => this.gallery()[Math.min(this.selected(), this.gallery().length - 1)] ?? null);
  readonly icon = computed(() => categoryIcon(this.product()?.category));
  readonly stock = computed(() => {
    const count = this.product()?.stockQuantity ?? 0;
    if (count < 1) return { tone: 'out', label: 'Out of stock' };
    if (count <= LOW_STOCK) return { tone: 'low', label: `Low stock: ${count} left` };
    return { tone: 'in', label: 'In stock, ready to ship' };
  });

  ngOnInit(): void {
    // Follow the id in the URL: choosing a related product reuses this page.
    this.route.paramMap
      .pipe(
        map((params) => Number(params.get('id'))),
        tap(() => {
          this.loading.set(true);
          this.error.set('');
          this.message.set('');
          this.cartError.set('');
          this.selected.set(0);
          this.related.set([]);
        }),
        switchMap((id) => this.service.get(id).pipe(catchError((e: { message?: string }) => {
          this.error.set(e.message || 'This product could not be loaded.');
          return of(null);
        }))),
        tap((item) => {
          this.product.set(item);
          this.loading.set(false);
          if (item) {
            const price = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 }).format(item.price);
            this.seo.set(item.name, item.description || `${item.brand} ${item.name} for ${price} at RigForge. ${item.category}, delivered across India.`);
          } else {
            this.seo.set('Product not found', null, { noindex: true });
          }
        }),
        switchMap((item) => (item ? this.relatedTo(item) : of([]))),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((related) => this.related.set(related));
  }

  select(index: number): void {
    this.selected.set(index);
  }
  imageFailed(url: string): void {
    this.broken.update((set) => new Set([...set, url]));
    this.selected.set(0);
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

  /** Same subcategory when there is one, otherwise the same category; never the product itself. */
  private relatedTo(item: Product) {
    return this.service
      .list({
        categoryId: item.categoryId,
        subcategoryId: item.subcategoryId ?? undefined,
        size: RELATED_COUNT + 1,
        sort: 'newest',
      })
      .pipe(
        map((page) => page.content.filter((other) => other.id !== item.id).slice(0, RELATED_COUNT)),
        catchError(() => of([])),
      );
  }
}
