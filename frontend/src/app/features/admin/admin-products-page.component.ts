import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import {
  catchError,
  debounceTime,
  distinctUntilChanged,
  map,
  merge,
  of,
  startWith,
  switchMap,
  tap,
  Subject,
} from 'rxjs';
import { Product } from '../../core/models/api.models';
import { ProductService } from '../catalog/product.service';

@Component({
  selector: 'app-admin-products-page',
  imports: [CurrencyPipe, ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-products-page.component.html',
  styleUrl: './admin-products-page.component.scss',
})
export class AdminProductsPageComponent implements OnInit {
  private readonly service = inject(ProductService);
  private readonly requestedPage = new Subject<number>();
  readonly search = new FormControl('', { nonNullable: true });
  readonly products = signal<Product[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly page = signal(0);
  readonly pages = signal(1);
  readonly total = signal(0);

  ngOnInit(): void {
    const searchRequests = this.search.valueChanges.pipe(
      startWith(this.search.value),
      debounceTime(300),
      distinctUntilChanged(),
      map((term) => ({ term, page: 0 })),
    );
    const pageRequests = this.requestedPage.pipe(
      map((page) => ({ term: this.search.value, page })),
    );

    merge(searchRequests, pageRequests)
      .pipe(
        tap(({ page }) => {
          this.page.set(page);
          this.loading.set(true);
          this.error.set('');
        }),
        switchMap(({ term, page }) =>
          this.service.search(term.trim(), page, 12).pipe(
            catchError((error: { message?: string }) => {
              this.error.set(error.message || 'Could not load products.');
              return of(null);
            }),
          ),
        ),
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

  goToPage(page: number): void {
    if (page < 0 || page >= this.pages()) return;
    this.requestedPage.next(page);
  }

  retry(): void {
    this.requestedPage.next(this.page());
  }
}
