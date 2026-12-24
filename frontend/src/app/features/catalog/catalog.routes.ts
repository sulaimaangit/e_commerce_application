import { Routes } from '@angular/router';
export const CATALOG_ROUTES: Routes = [
  {
    path: '', title: 'Shop PC components', data: { description: 'Browse processors, graphics cards, motherboards, memory, storage, cooling, monitors and peripherals with prices in INR.' },
    loadComponent: () =>
      import('./product-list-page.component').then((m) => m.ProductListPageComponent),
  },
  {
    path: ':id', data: { seo: 'page' },
    loadComponent: () =>
      import('./product-detail-page.component').then((m) => m.ProductDetailPageComponent),
  },
];
