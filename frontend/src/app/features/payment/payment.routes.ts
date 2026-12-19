import { Routes } from '@angular/router';
export const PAYMENT_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./payment-page.component').then((page) => page.PaymentPageComponent),
  },
  {
    path: 'result/:orderId',
    loadComponent: () =>
      import('./payment-result-page.component').then((page) => page.PaymentResultPageComponent),
  },
];
