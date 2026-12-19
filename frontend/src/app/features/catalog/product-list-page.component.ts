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
  templateUrl: './product-list-page.component.html',
  styleUrl: './product-list-page.component.scss',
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
