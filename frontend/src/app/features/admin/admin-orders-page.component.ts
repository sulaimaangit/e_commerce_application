import { CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { catchError, debounceTime, distinctUntilChanged, map, of, switchMap, tap } from 'rxjs';
import { BadgeComponent } from '../../shared/badge.component';
import { CopyButtonComponent } from '../../shared/copy-button.component';
import { AdminService } from './admin.service';
import {
  AdminOrderPage,
  AdminOrderQuery,
  OrderSort,
  OrderStatus,
  PaymentMethod,
  PaymentStatus,
} from './admin.models';
import {
  IST,
  IST_DATE_TIME,
  ORDER_STATUSES,
  ORDER_STATUS_LABEL,
  PAYMENT_METHODS,
  PAYMENT_METHOD_LABEL,
  PAYMENT_STATUSES,
  PAYMENT_STATUS_LABEL,
  orderStatusTone,
  paymentStatusTone,
} from './admin-labels';

const SORTS: OrderSort[] = ['created_desc', 'created_asc', 'total_desc', 'total_asc'];
const DATE = /^\d{4}-\d{2}-\d{2}$/;

/** Reads the page URL; anything unrecognised is dropped rather than sent to the API. */
export function parseOrderQuery(params: ParamMap): AdminOrderQuery {
  const status = params.get('status') as OrderStatus | null;
  const method = params.get('paymentMethod') as PaymentMethod | null;
  const payStatus = params.get('paymentStatus') as PaymentStatus | null;
  const sort = params.get('sort') as OrderSort | null;
  const from = params.get('from');
  const to = params.get('to');
  const page = Number(params.get('page'));
  return {
    status: status && ORDER_STATUSES.includes(status) ? status : undefined,
    paymentMethod: method && PAYMENT_METHODS.includes(method) ? method : undefined,
    paymentStatus: payStatus && PAYMENT_STATUSES.includes(payStatus) ? payStatus : undefined,
    from: from && DATE.test(from) ? from : undefined,
    to: to && DATE.test(to) ? to : undefined,
    q: params.get('q')?.trim() || undefined,
    sort: sort && SORTS.includes(sort) ? sort : undefined,
    page: Number.isInteger(page) && page > 0 ? page : 0,
  };
}

@Component({
  selector: 'app-admin-orders-page',
  imports: [ReactiveFormsModule, RouterLink, CurrencyPipe, DatePipe, BadgeComponent, CopyButtonComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-orders-page.component.html',
  styleUrl: './admin-orders-page.component.scss',
})
export class AdminOrdersPageComponent implements OnInit {
  private readonly admin = inject(AdminService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly ist = IST;
  readonly dateTime = IST_DATE_TIME;
  readonly statusLabel = ORDER_STATUS_LABEL;
  readonly methodLabel = PAYMENT_METHOD_LABEL;
  readonly payLabel = PAYMENT_STATUS_LABEL;
  readonly statusTone = orderStatusTone;
  readonly payTone = paymentStatusTone;
  readonly statuses = ORDER_STATUSES;
  readonly methods = PAYMENT_METHODS;
  readonly payStatuses = PAYMENT_STATUSES;

  readonly search = new FormControl('', { nonNullable: true });
  readonly filters = new FormGroup({
    paymentMethod: new FormControl<PaymentMethod | ''>('', { nonNullable: true }),
    paymentStatus: new FormControl<PaymentStatus | ''>('', { nonNullable: true }),
    from: new FormControl('', { nonNullable: true }),
    to: new FormControl('', { nonNullable: true }),
  });

  readonly query = signal<AdminOrderQuery>({});
  readonly result = signal<AdminOrderPage | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly dateError = signal('');

  readonly orders = computed(() => this.result()?.content ?? []);
  readonly sort = computed(() => this.query().sort ?? 'created_desc');
  readonly page = computed(() => this.query().page ?? 0);
  readonly tabs = computed(() => {
    const counts = this.result()?.statusCounts;
    const all = counts ? Object.values(counts).reduce((sum, n) => sum + n, 0) : null;
    return [
      { status: undefined as OrderStatus | undefined, label: 'All', count: all },
      ...ORDER_STATUSES.map((status) => ({ status, label: ORDER_STATUS_LABEL[status], count: counts?.[status] ?? null })),
    ];
  });
  readonly filtered = computed(() => {
    const q = this.query();
    return !!(q.status || q.paymentMethod || q.paymentStatus || q.from || q.to || q.q);
  });

  ngOnInit(): void {
    this.search.valueChanges
      .pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe((term) => this.navigate({ q: term.trim() || null }));

    this.route.queryParamMap
      .pipe(
        map((params) => parseOrderQuery(params)),
        tap((query) => {
          this.query.set(query);
          this.search.setValue(query.q ?? '', { emitEvent: false });
          this.filters.setValue(
            {
              paymentMethod: query.paymentMethod ?? '',
              paymentStatus: query.paymentStatus ?? '',
              from: query.from ?? '',
              to: query.to ?? '',
            },
            { emitEvent: false },
          );
          this.loading.set(true);
          this.error.set('');
        }),
        switchMap((query) =>
          this.admin.searchOrders(query).pipe(
            catchError((e: { message?: string }) => {
              this.error.set(e.message || 'Could not load orders.');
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

  selectTab(status: OrderStatus | undefined): void {
    this.navigate({ status: status ?? null });
  }

  applyFilters(): void {
    const { paymentMethod, paymentStatus, from, to } = this.filters.getRawValue();
    this.dateError.set('');
    if (from && to && from > to) {
      this.dateError.set('The start date cannot be after the end date.');
      return;
    }
    this.navigate({
      paymentMethod: paymentMethod || null,
      paymentStatus: paymentStatus || null,
      from: from || null,
      to: to || null,
    });
  }

  /** Clicking a sortable column header flips between its two directions. */
  toggleSort(column: 'created' | 'total'): void {
    const current = this.sort();
    const next: OrderSort =
      current === `${column}_desc` ? (`${column}_asc` as OrderSort) : (`${column}_desc` as OrderSort);
    this.navigate({ sort: next === 'created_desc' ? null : next }, false);
  }
  ariaSort(column: 'created' | 'total'): 'ascending' | 'descending' | 'none' {
    const current = this.sort();
    if (current === `${column}_asc`) return 'ascending';
    if (current === `${column}_desc`) return 'descending';
    return 'none';
  }

  clearAll(): void {
    this.dateError.set('');
    this.navigate({ status: null, paymentMethod: null, paymentStatus: null, from: null, to: null, q: null });
  }
  go(page: number): void {
    this.navigate({ page: page > 0 ? page : null }, false);
  }
  retry(): void {
    this.navigate({}, false);
  }

  private navigate(change: Record<string, unknown>, resetPage = true): void {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: resetPage ? { page: null, ...change } : change,
      queryParamsHandling: 'merge',
    });
  }
}
