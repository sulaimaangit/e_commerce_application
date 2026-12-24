import { Routes } from '@angular/router';
export const ORDER_ROUTES: Routes = [
  {
    path: '', title: 'Your orders',
    loadComponent: () => import('./orders-page.component').then((page) => page.OrdersPageComponent),
  },
  {
    path: ':id', title: 'Order details',
    loadComponent: () =>
      import('./order-detail-page.component').then((page) => page.OrderDetailPageComponent),
  },
];
