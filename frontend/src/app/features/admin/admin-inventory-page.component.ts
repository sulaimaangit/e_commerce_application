import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';
import { catchError, debounceTime, distinctUntilChanged, forkJoin, map, of, switchMap, tap } from 'rxjs';
import { BadgeComponent } from '../../shared/badge.component';
import { CopyButtonComponent } from '../../shared/copy-button.component';
import { Brand, Category } from '../../core/models/api.models';
import { TaxonomyService } from '../../core/services/taxonomy.service';
import { AdminService } from './admin.service';
import { InventoryPage, InventoryQuery, InventoryRow, InventorySort, StockChange, StockStatus } from './admin.models';
import { IST, IST_DATE_TIME, STOCK_STATUS_LABEL, stockTone } from './admin-labels';
import { InventoryDrawerComponent } from './inventory-drawer.component';
import { StockAdjustDialogComponent } from './stock-adjust-dialog.component';

const STATUSES: StockStatus[] = ['IN_STOCK', 'LOW_STOCK', 'OUT_OF_STOCK'];
const SORTS: InventorySort[] = ['name_asc', 'name_desc', 'available_asc', 'available_desc', 'updated_desc', 'updated_asc'];

function id(value: string | null): number | undefined {
  return value && /^\d+$/.test(value) && Number(value) > 0 ? Number(value) : undefined;
}

/** Reads the page URL; anything unrecognised is dropped rather than sent to the API. */
export function parseInventoryQuery(params: ParamMap): InventoryQuery {
  const status = params.get('status') as StockStatus | null;
  const sort = params.get('sort') as InventorySort | null;
  const page = Number(params.get('page'));
  return {
    q: params.get('q')?.trim() || undefined,
    brandId: id(params.get('brandId')),
    categoryId: id(params.get('categoryId')),
    subcategoryId: id(params.get('subcategoryId')),
    status: status && STATUSES.includes(status) ? status : undefined,
    sort: sort && SORTS.includes(sort) ? sort : undefined,
    page: Number.isInteger(page) && page > 0 ? page : 0,
  };
}

@Component({
  selector: 'app-admin-inventory-page',
  imports: [
    ReactiveFormsModule,
    DatePipe,
    BadgeComponent,
    CopyButtonComponent,
    InventoryDrawerComponent,
    StockAdjustDialogComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-inventory-page.component.html',
  styleUrl: './admin-inventory-page.component.scss',
})
export class AdminInventoryPageComponent implements OnInit {
  private readonly admin = inject(AdminService);
  private readonly taxonomy = inject(TaxonomyService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly ist = IST;
  readonly dateTime = IST_DATE_TIME;
  readonly statusLabel = STOCK_STATUS_LABEL;
  readonly tone = stockTone;
  readonly statuses = STATUSES;

  readonly search = new FormControl('', { nonNullable: true });
  readonly filters = new FormGroup({
    brandId: new FormControl<number | null>(null),
    categoryId: new FormControl<number | null>(null),
    subcategoryId: new FormControl<number | null>(null),
    status: new FormControl<StockStatus | ''>('', { nonNullable: true }),
    sort: new FormControl<InventorySort>('name_asc', { nonNullable: true }),
  });

  readonly brands = signal<Brand[]>([]);
  readonly categories = signal<Category[]>([]);
  readonly query = signal<InventoryQuery>({});
  readonly result = signal<InventoryPage | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly exporting = signal(false);
  readonly drawerFor = signal<number | null>(null);
  readonly dialog = signal<{ row: InventoryRow; type: StockChange } | null>(null);
  readonly notice = signal('');

  readonly rows = computed(() => this.result()?.content ?? []);
  readonly page = computed(() => this.query().page ?? 0);
  readonly subcategories = computed(
    () => this.categories().find((c) => c.id === this.query().categoryId)?.subcategories ?? [],
  );
  readonly filtered = computed(() => {
    const q = this.query();
    return !!(q.q || q.brandId || q.categoryId || q.subcategoryId || q.status);
  });

  ngOnInit(): void {
    forkJoin({ brands: this.taxonomy.brands(true), categories: this.taxonomy.categories(true) })
      .pipe(catchError(() => of(null)))
      .subscribe((lists) => {
        if (!lists) return;
        this.brands.set(lists.brands);
        this.categories.set(lists.categories);
      });

    this.search.valueChanges
      .pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe((term) => this.navigate({ q: term.trim() || null }));

    this.route.queryParamMap
      .pipe(
        map((params) => parseInventoryQuery(params)),
        tap((query) => {
          this.query.set(query);
          this.search.setValue(query.q ?? '', { emitEvent: false });
          this.filters.setValue(
            {
              brandId: query.brandId ?? null,
              categoryId: query.categoryId ?? null,
              subcategoryId: query.subcategoryId ?? null,
              status: query.status ?? '',
              sort: query.sort ?? 'name_asc',
            },
            { emitEvent: false },
          );
          this.loading.set(true);
          this.error.set('');
        }),
        switchMap((query) =>
          this.admin.searchInventory(query).pipe(
            catchError((e: { message?: string }) => {
              this.error.set(e.message || 'Could not load inventory.');
              return of(null);
            }),
          ),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((page) => {
        this.loading.set(false);
        if (page) this.result.set(page);
      });
  }

  applyFilters(): void {
    const { brandId, categoryId, subcategoryId, status, sort } = this.filters.getRawValue();
    const categoryChanged = categoryId !== (this.query().categoryId ?? null);
    this.navigate({
      brandId,
      categoryId,
      subcategoryId: categoryChanged ? null : subcategoryId, // a subcategory belongs to one category
      status: status || null,
      sort: sort === 'name_asc' ? null : sort,
    });
  }
  filterByStatus(status: StockStatus | null): void {
    this.navigate({ status });
  }
  clearAll(): void {
    this.navigate({ q: null, brandId: null, categoryId: null, subcategoryId: null, status: null });
  }
  go(page: number): void {
    this.navigate({ page: page > 0 ? page : null }, false);
  }
  retry(): void {
    this.navigate({}, false);
  }

  startChange(row: InventoryRow, type: StockChange): void {
    this.notice.set('');
    this.dialog.set({ row, type });
  }
  /** The list dialog applied a change: close it, say so, and reload the table. */
  onSaved(): void {
    this.dialog.set(null);
    this.notice.set('Stock updated.');
    this.reload();
  }
  reload(): void {
    this.navigate({}, false);
    // navigating to the same URL does not re-emit, so fetch directly as well
    this.loading.set(true);
    this.admin.searchInventory(this.query()).subscribe({
      next: (page) => {
        this.result.set(page);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(e.message || 'Could not load inventory.');
        this.loading.set(false);
      },
    });
  }
  /** The row in the dialog is stale (e.g. a conflict); swap in the freshly loaded one. */
  onRefreshed(detail: { stock: InventoryRow }): void {
    const current = this.dialog();
    if (current) this.dialog.set({ ...current, row: detail.stock });
    this.reload();
  }

  exportCsv(): void {
    if (this.exporting()) return;
    this.exporting.set(true);
    this.admin.exportInventory(this.query()).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = 'rigforge-inventory.csv';
        link.click();
        URL.revokeObjectURL(url);
        this.exporting.set(false);
      },
      error: (e) => {
        this.error.set(e.message || 'Could not export the list.');
        this.exporting.set(false);
      },
    });
  }

  private navigate(change: Record<string, unknown>, resetPage = true): void {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: resetPage ? { page: null, ...change } : change,
      queryParamsHandling: 'merge',
    });
  }
}
