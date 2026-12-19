import { Routes } from '@angular/router';
export const CHECKOUT_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./checkout-page.component').then((page) => page.CheckoutPageComponent),
  },
  {
    path: 'confirmation/:id',
    loadComponent: () =>
      import('./order-confirmation-page.component').then(
        (page) => page.OrderConfirmationPageComponent,
      ),
  },
];
