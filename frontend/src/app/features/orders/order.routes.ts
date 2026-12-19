import { Routes } from '@angular/router';
export const ORDER_ROUTES: Routes = [
  { path: '', loadComponent: () => import('./order-pages').then(m => m.OrdersPageComponent) },
  { path: ':id', loadComponent: () => import('./order-pages').then(m => m.OrderDetailPageComponent) },
];
