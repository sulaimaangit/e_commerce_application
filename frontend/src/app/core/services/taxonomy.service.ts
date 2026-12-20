import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiClient } from './api-client.service';
import { Brand, Category, Subcategory } from '../models/api.models';

export interface BrandInput {
  name: string;
  active?: boolean;
}
export interface CategoryInput {
  name: string;
  description?: string | null;
  displayOrder?: number;
  active?: boolean;
}
export interface SubcategoryInput {
  name: string;
  displayOrder?: number;
  active?: boolean;
}

/** Brand / category / subcategory master data (public reads, admin writes). */
@Injectable({ providedIn: 'root' })
export class TaxonomyService {
  private readonly api = inject(ApiClient);

  brands(includeInactive = false): Observable<Brand[]> {
    return this.api.get<Brand[]>('/brands', includeInactive ? { includeInactive: true } : undefined);
  }
  createBrand(input: BrandInput) {
    return this.api.post<Brand>('/brands', input);
  }
  updateBrand(id: number, input: BrandInput) {
    return this.api.put<Brand>(`/brands/${id}`, input);
  }
  deactivateBrand(id: number) {
    return this.api.patch<Brand>(`/brands/${id}/deactivate`, {});
  }

  /** Categories with their subcategories nested. */
  categories(includeInactive = false): Observable<Category[]> {
    return this.api.get<Category[]>('/categories', includeInactive ? { includeInactive: true } : undefined);
  }
  createCategory(input: CategoryInput) {
    return this.api.post<Category>('/categories', input);
  }
  updateCategory(id: number, input: CategoryInput) {
    return this.api.put<Category>(`/categories/${id}`, input);
  }
  deactivateCategory(id: number) {
    return this.api.patch<Category>(`/categories/${id}/deactivate`, {});
  }

  createSubcategory(categoryId: number, input: SubcategoryInput) {
    return this.api.post<Subcategory>(`/categories/${categoryId}/subcategories`, input);
  }
  updateSubcategory(id: number, input: SubcategoryInput) {
    return this.api.put<Subcategory>(`/subcategories/${id}`, input);
  }
  deactivateSubcategory(id: number) {
    return this.api.patch<Subcategory>(`/subcategories/${id}/deactivate`, {});
  }
}
