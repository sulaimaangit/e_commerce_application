import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import {
  Subject,
  catchError,
  debounceTime,
  map,
  merge,
  of,
  startWith,
  switchMap,
  tap,
} from 'rxjs';
import { Brand, Category, Product, ProductQuery } from '../../core/models/api.models';
import { TaxonomyService } from '../../core/services/taxonomy.service';
import { ProductService } from '../catalog/product.service';
import { ConfirmService } from '../../core/services/confirm.service';
import { ToastService } from '../../core/services/toast.service';
import { apiErrorMessage } from '../../core/forms/api-field-errors';
import { AdminService } from './admin.service';

type StockFilter = 'all' | 'in' | 'out';

@Component({
  selector: 'app-admin-products-page',
  imports: [CurrencyPipe, ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-products-page.component.html',
  styleUrl: './admin-products-page.component.scss',
})
export class AdminProductsPageComponent implements OnInit {
  private readonly service = inject(ProductService);
  private readonly taxonomy = inject(TaxonomyService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly admin = inject(AdminService);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);
  private readonly requestedPage = new Subject<number>();
  /** The product whose delete request is in flight, so only its button is disabled. */
  readonly deletingId = signal<number | null>(null);

  readonly filters = new FormGroup({
    q: new FormControl('', { nonNullable: true }),
    brandId: new FormControl<number | null>(null),
    categoryId: new FormControl<number | null>(null),
    subcategoryId: new FormControl<number | null>(null),
    stock: new FormControl<StockFilter>('all', { nonNullable: true }),
  });
  readonly brands = signal<Brand[]>([]);
  readonly categories = signal<Category[]>([]);
  private readonly categoryId = signal<number | null>(null);
  readonly subcategories = computed(
    () => this.categories().find((category) => category.id === this.categoryId())?.subcategories ?? [],
  );
  readonly products = signal<Product[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly page = signal(0);
  readonly pages = signal(1);
  readonly total = signal(0);

  constructor() {
    // Picking a different category invalidates the previously chosen subcategory.
    this.filters.controls.categoryId.valueChanges.pipe(takeUntilDestroyed()).subscribe((id) => {
      this.categoryId.set(id);
      this.filters.controls.subcategoryId.setValue(null, { emitEvent: false });
    });
  }

  ngOnInit(): void {
    this.taxonomy.brands(true).subscribe({ next: (brands) => this.brands.set(brands), error: () => undefined });
    this.taxonomy.categories(true).subscribe({
      next: (categories) => this.categories.set(categories),
      error: () => undefined,
    });

    const filterChanges = this.filters.valueChanges.pipe(
      startWith(this.filters.getRawValue()),
      debounceTime(300),
      map(() => 0),
    );
    merge(filterChanges, this.requestedPage)
      .pipe(
        tap((page) => {
          this.page.set(page);
          this.loading.set(true);
          this.error.set('');
        }),
        switchMap((page) =>
          this.service.list({ ...this.query(), page, size: 12, sort: 'name' }).pipe(
            catchError((error: { message?: string }) => {
              this.error.set(error.message || 'Could not load products.');
              return of(null);
            }),
          ),
        ),
        // ngOnInit is not an injection context, so the DestroyRef has to be passed explicitly.
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((result) => {
        this.loading.set(false);
        if (!result) {
          this.products.set([]);
          return;
        }
        this.products.set(result.content);
        this.page.set(result.page);
        this.pages.set(Math.max(1, result.totalPages));
        this.total.set(result.totalElements);
      });
  }

  filtered(): boolean {
    const value = this.filters.getRawValue();
    return !!(value.q.trim() || value.brandId || value.categoryId || value.subcategoryId || value.stock !== 'all');
  }
  clearFilters(): void {
    this.filters.reset({ q: '', brandId: null, categoryId: null, subcategoryId: null, stock: 'all' });
  }
  goToPage(page: number): void {
    if (page < 0 || page >= this.pages()) return;
    this.requestedPage.next(page);
  }
  /**
   * Removes a product from the store after confirmation. The catalog keeps a soft-deleted record,
   * so existing orders that reference it are unaffected.
   */
  async remove(product: Product): Promise<void> {
    if (this.deletingId() !== null) return;
    const sure = await this.confirm.ask({
      title: `Delete ${product.name}?`,
      message: 'It will disappear from the store and from search straight away. Past orders that include it are kept.',
      confirmLabel: 'Delete product',
      danger: true,
    });
    if (!sure) return;
    this.deletingId.set(product.id);
    this.admin.deleteProduct(product.id).subscribe({
      next: () => {
        this.deletingId.set(null);
        this.toast.show(`${product.name} deleted.`);
        // Step back a page when the last product on this page was removed.
        const page = this.products().length === 1 && this.page() > 0 ? this.page() - 1 : this.page();
        this.requestedPage.next(page);
      },
      error: (e) => {
        this.deletingId.set(null);
        this.toast.show(apiErrorMessage(e, 'Could not delete the product.'));
      },
    });
  }
  retry(): void {
    this.requestedPage.next(this.page());
  }

  private query(): ProductQuery {
    const value = this.filters.getRawValue();
    return {
      q: value.q.trim() || undefined,
      brandIds: value.brandId ? [value.brandId] : undefined,
      categoryId: value.categoryId ?? undefined,
      subcategoryId: value.subcategoryId ?? undefined,
      inStock: value.stock === 'in' ? true : value.stock === 'out' ? false : undefined,
    };
  }
}
