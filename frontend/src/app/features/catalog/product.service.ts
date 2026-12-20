import { Injectable, inject } from '@angular/core';
import { ApiClient, QueryParams } from '../../core/services/api-client.service';
import { Page, Product, ProductFacets, ProductQuery } from '../../core/models/api.models';

/** Maps the UI-side query onto the API's parameter names. */
export function productParams(query: ProductQuery): QueryParams {
  return {
    categoryId: query.categoryId,
    subcategoryId: query.subcategoryId,
    brandId: query.brandIds?.length ? query.brandIds : undefined,
    minPrice: query.minPrice,
    maxPrice: query.maxPrice,
    inStock: query.inStock,
    q: query.q?.trim() || undefined,
    sort: query.sort,
    page: query.page,
    size: query.size,
  };
}

@Injectable({ providedIn: 'root' })
export class ProductService {
  private readonly api = inject(ApiClient);
  list(query: ProductQuery) {
    return this.api.get<Page<Product>>('/products', productParams(query));
  }
  facets(query: ProductQuery) {
    const { page: _page, size: _size, sort: _sort, ...filters } = query;
    return this.api.get<ProductFacets>('/products/facets', productParams(filters));
  }
  search(search: string, page: number, size = 12, sortBy = 'name', direction = 'asc') {
    return this.api.get<Page<Product>>('/products', { search, page, size, sortBy, direction });
  }
  get(id: number) {
    return this.api.get<Product>(`/products/${id}`);
  }
}
