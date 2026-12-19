import { Injectable, inject } from '@angular/core';
import { ApiClient } from '../../core/services/api-client.service';
import { Page, Product } from '../../core/models/api.models';

@Injectable({ providedIn: 'root' })
export class ProductService {
  private readonly api = inject(ApiClient);
  search(search: string, page: number, size = 12, sortBy = 'name', direction = 'asc') {
    return this.api.get<Page<Product>>('/products', { search, page, size, sortBy, direction });
  }
  get(id: number) {
    return this.api.get<Product>(`/products/${id}`);
  }
}
