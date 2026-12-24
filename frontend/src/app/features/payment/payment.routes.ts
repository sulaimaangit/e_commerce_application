import { Routes } from '@angular/router';
export const PAYMENT_ROUTES: Routes = [
  {
    path: '', title: 'Payment',
    loadComponent: () =>
      import('./payment-page.component').then((page) => page.PaymentPageComponent),
  },
  {
    path: 'result/:orderId', title: 'Payment status',
    loadComponent: () =>
      import('./payment-result-page.component').then((page) => page.PaymentResultPageComponent),
  },
];
