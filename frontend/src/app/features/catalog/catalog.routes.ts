import { Routes } from '@angular/router';
export const CATALOG_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./product-list-page.component').then((m) => m.ProductListPageComponent),
  },
  {
    path: ':id',
    loadComponent: () =>
      import('./product-detail-page.component').then((m) => m.ProductDetailPageComponent),
  },
];
