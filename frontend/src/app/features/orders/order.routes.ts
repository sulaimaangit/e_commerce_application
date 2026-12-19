import { Routes } from '@angular/router';
export const ORDER_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () => import('./orders-page.component').then((page) => page.OrdersPageComponent),
  },
  {
    path: ':id',
    loadComponent: () =>
      import('./order-detail-page.component').then((page) => page.OrderDetailPageComponent),
  },
];
