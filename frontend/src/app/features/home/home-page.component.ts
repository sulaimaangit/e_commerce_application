import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { forkJoin, catchError, of } from 'rxjs';
import { Category, Facet, Page, Product } from '../../core/models/api.models';
import { TaxonomyService } from '../../core/services/taxonomy.service';
import { ProductService } from '../catalog/product.service';
import { ProductCardComponent } from '../../shared/product-card.component';
import { categoryIcon } from '../../shared/category-icons';

const NEW_COUNT = 4;
const FEATURED_COUNT = 8;
const BRAND_COUNT = 10;
const empty: Page<Product> = { content: [], page: 0, size: 0, totalElements: 0, totalPages: 0 };

@Component({
  selector: 'app-home-page',
  imports: [RouterLink, ProductCardComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './home-page.component.html',
  styleUrl: './home-page.component.scss',
})
export class HomePageComponent implements OnInit {
  private readonly service = inject(ProductService);
  private readonly taxonomy = inject(TaxonomyService);
  readonly newArrivals = signal<Product[]>([]);
  private readonly inStock = signal<Product[]>([]);
  /** In-stock products not already shown as new arrivals. */
  readonly products = computed(() => {
    const shown = new Set(this.newArrivals().map((p) => p.id));
    return this.inStock().filter((p) => !shown.has(p.id)).slice(0, FEATURED_COUNT);
  });
  readonly brands = signal<Facet[]>([]);
  readonly categories = signal<Category[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly icon = categoryIcon;

  ngOnInit(): void {
    this.taxonomy.categories().subscribe({
      next: (categories) => this.categories.set(categories.filter((c) => c.active).slice(0, 12)),
      error: () => this.categories.set([]),
    });
    // Brands with products listed, most products first: real catalogue data, no invented popularity.
    this.service.facets({}).subscribe({
      next: (facets) =>
        this.brands.set(
          facets.brands
            .filter((b) => b.count > 0)
            .sort((a, b) => b.count - a.count || a.name.localeCompare(b.name))
            .slice(0, BRAND_COUNT),
        ),
      error: () => this.brands.set([]),
    });
    let failed = '';
    const fail = (e: { message?: string }) => {
      failed = e.message || 'Products could not be loaded.';
      return of(empty);
    };
    forkJoin({
      fresh: this.service.list({ sort: 'newest', size: NEW_COUNT }).pipe(catchError(fail)),
      stocked: this.service.list({ inStock: true, sort: 'name', size: FEATURED_COUNT + NEW_COUNT }).pipe(catchError(fail)),
    }).subscribe(({ fresh, stocked }) => {
      this.newArrivals.set(fresh.content);
      this.inStock.set(stocked.content);
      this.error.set(fresh.content.length || stocked.content.length ? '' : failed);
      this.loading.set(false);
    });
  }
}
