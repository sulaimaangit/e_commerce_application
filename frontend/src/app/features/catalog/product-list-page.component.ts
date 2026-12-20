import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { catchError, debounceTime, distinctUntilChanged, forkJoin, map, of, switchMap, tap } from 'rxjs';
import {
  Category,
  Facet,
  Product,
  ProductFacets,
  ProductQuery,
} from '../../core/models/api.models';
import { TaxonomyService } from '../../core/services/taxonomy.service';
import { ProductCardComponent } from '../../shared/product-card.component';
import { SORT_OPTIONS, hasActiveFilters, parseCatalogQuery } from './catalog-query';
import { ProductService } from './product.service';

const PAGE_SIZE = 12;

interface Crumb {
  label: string;
  link?: Record<string, number>;
}

@Component({
  selector: 'app-product-list-page',
  imports: [ReactiveFormsModule, RouterLink, ProductCardComponent, CurrencyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './product-list-page.component.html',
  styleUrl: './product-list-page.component.scss',
})
export class ProductListPageComponent implements OnInit {
  private readonly service = inject(ProductService);
  private readonly taxonomy = inject(TaxonomyService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly sortOptions = SORT_OPTIONS;
  readonly search = new FormControl('', { nonNullable: true });
  readonly priceForm = new FormGroup({
    min: new FormControl<number | null>(null, [Validators.min(0)]),
    max: new FormControl<number | null>(null, [Validators.min(0)]),
  });
  readonly query = signal<ProductQuery>({});
  readonly products = signal<Product[]>([]);
  readonly facets = signal<ProductFacets | null>(null);
  readonly categories = signal<Category[]>([]);
  readonly brandNames = signal<Map<number, string>>(new Map());
  readonly loading = signal(true);
  readonly error = signal('');
  readonly pages = signal(1);
  readonly total = signal(0);
  readonly filtersOpen = signal(false);
  readonly priceError = signal('');

  readonly page = computed(() => this.query().page ?? 0);
  readonly sort = computed(() => this.query().sort ?? 'name');
  readonly filtered = computed(() => hasActiveFilters(this.query()));
  readonly selectedCategory = computed(() =>
    this.categories().find((category) => category.id === this.query().categoryId),
  );
  readonly selectedSubcategory = computed(() =>
    this.selectedCategory()?.subcategories.find((sub) => sub.id === this.query().subcategoryId),
  );
  readonly title = computed(
    () => this.selectedSubcategory()?.name ?? this.selectedCategory()?.name ?? 'All products',
  );
  readonly crumbs = computed<Crumb[]>(() => {
    const category = this.selectedCategory();
    const sub = this.selectedSubcategory();
    if (!category) return [{ label: 'All products' }];
    if (!sub) return [{ label: category.name }];
    return [{ label: category.name, link: { categoryId: category.id } }, { label: sub.name }];
  });

  /** Categories that have products under the other filters, plus the selected one. */
  readonly categoryOptions = computed(() => {
    const counts = this.countById(this.facets()?.categories);
    return this.categories()
      .map((category) => ({ category, count: counts.get(category.id) ?? 0 }))
      .filter(({ category, count }) => count > 0 || category.id === this.query().categoryId);
  });
  readonly subcategoryOptions = computed(() => {
    const category = this.selectedCategory();
    if (!category) return [];
    const counts = this.countById(this.facets()?.subcategories);
    return category.subcategories
      .map((sub) => ({ sub, count: counts.get(sub.id) ?? 0 }))
      .filter(({ sub, count }) => count > 0 || sub.id === this.query().subcategoryId);
  });
  readonly brandOptions = computed(() => {
    const selected = this.query().brandIds ?? [];
    const options: Facet[] = [...(this.facets()?.brands ?? [])];
    for (const id of selected) {
      if (!options.some((brand) => brand.id === id)) {
        options.push({ id, name: this.brandNames().get(id) ?? `Brand ${id}`, count: 0 });
      }
    }
    return options.sort((a, b) => a.name.localeCompare(b.name));
  });

  ngOnInit(): void {
    this.taxonomy.categories().subscribe({
      next: (categories) => this.categories.set(categories),
      error: () => this.categories.set([]),
    });
    this.taxonomy.brands().subscribe({
      next: (brands) => this.brandNames.set(new Map(brands.map((brand) => [brand.id, brand.name]))),
      error: () => undefined,
    });

    this.search.valueChanges
      .pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe((term) => this.navigate({ q: term.trim() || null }));

    this.route.queryParamMap
      .pipe(
        map((params) => parseCatalogQuery(params)),
        tap((query) => {
          this.query.set(query);
          this.syncControls(query);
          this.loading.set(true);
          this.error.set('');
        }),
        switchMap((query) =>
          forkJoin({
            result: this.service.list({ ...query, size: PAGE_SIZE }).pipe(
              catchError((error: { message?: string }) => {
                this.error.set(error.message || 'We could not load the products.');
                return of(null);
              }),
            ),
            facets: this.service.facets(query).pipe(catchError(() => of(null))),
          }),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(({ result, facets }) => {
        this.loading.set(false);
        this.facets.set(facets);
        this.products.set(result?.content ?? []);
        this.pages.set(Math.max(result?.totalPages ?? 1, 1));
        this.total.set(result?.totalElements ?? 0);
      });
  }

  selectCategory(id: number | null): void {
    this.navigate({ categoryId: id, subcategoryId: null });
  }
  selectSubcategory(id: number | null): void {
    this.navigate({ subcategoryId: id });
  }
  toggleBrand(id: number, checked: boolean): void {
    const current = this.query().brandIds ?? [];
    const next = checked ? [...new Set([...current, id])] : current.filter((brand) => brand !== id);
    this.navigate({ brandId: next.length ? next : null });
  }
  toggleInStock(checked: boolean): void {
    this.navigate({ inStock: checked ? 'true' : null });
  }
  setSort(value: string): void {
    this.navigate({ sort: value === 'name' ? null : value });
  }
  applyPrice(): void {
    const { min, max } = this.priceForm.getRawValue();
    this.priceError.set('');
    if (this.priceForm.invalid) {
      this.priceError.set('Prices cannot be negative.');
      return;
    }
    if (min !== null && max !== null && min > max) {
      this.priceError.set('Minimum price cannot be above the maximum.');
      return;
    }
    this.navigate({ minPrice: min ?? null, maxPrice: max ?? null });
  }
  clearAll(): void {
    this.priceError.set('');
    this.navigate({
      categoryId: null,
      subcategoryId: null,
      brandId: null,
      minPrice: null,
      maxPrice: null,
      inStock: null,
      q: null,
    });
  }
  go(page: number): void {
    this.navigate({ page: page > 0 ? page : null }, false);
  }
  retry(): void {
    this.navigate({}, false);
  }

  /** Updates the URL; the page reloads from it. Any filter change returns to page 1. */
  private navigate(change: Record<string, unknown>, resetPage = true): void {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: resetPage ? { page: null, ...change } : change,
      queryParamsHandling: 'merge',
    });
  }

  private syncControls(query: ProductQuery): void {
    if (this.search.value !== (query.q ?? '')) this.search.setValue(query.q ?? '', { emitEvent: false });
    this.priceForm.patchValue(
      { min: query.minPrice ?? null, max: query.maxPrice ?? null },
      { emitEvent: false },
    );
  }

  private countById(facets: { id: number; count: number }[] | undefined): Map<number, number> {
    return new Map((facets ?? []).map((facet) => [facet.id, facet.count]));
  }
}
