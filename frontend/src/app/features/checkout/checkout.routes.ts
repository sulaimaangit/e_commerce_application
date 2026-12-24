import { Routes } from '@angular/router';
export const CHECKOUT_ROUTES: Routes = [
  {
    path: '', title: 'Checkout',
    loadComponent: () =>
      import('./checkout-page.component').then((page) => page.CheckoutPageComponent),
  },
  {
    path: 'confirmation/:id', title: 'Order confirmed',
    loadComponent: () =>
      import('./order-confirmation-page.component').then(
        (page) => page.OrderConfirmationPageComponent,
      ),
  },
];
