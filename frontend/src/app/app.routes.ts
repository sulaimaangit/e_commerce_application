import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { adminGuard } from './core/guards/admin.guard';

export const routes: Routes = [
  {
    path: '',
    loadChildren: () => import('./features/home/home.routes').then((m) => m.HOME_ROUTES),
  },
  {
    path: 'auth',
    data: { noindex: true },
    loadChildren: () => import('./features/auth/auth.routes').then((m) => m.AUTH_ROUTES),
  },
  {
    path: 'catalog',
    data: { preload: true },
    loadChildren: () => import('./features/catalog/catalog.routes').then((m) => m.CATALOG_ROUTES),
  },
  {
    path: 'user',
    data: { noindex: true },
    canActivate: [authGuard],
    loadChildren: () => import('./features/user/user.routes').then((m) => m.USER_ROUTES),
  },
  {
    path: 'cart',
    data: { preload: true, noindex: true },
    loadChildren: () => import('./features/cart/cart.routes').then((m) => m.CART_ROUTES),
  },
  {
    path: 'checkout',
    data: { noindex: true },
    canActivate: [authGuard],
    loadChildren: () =>
      import('./features/checkout/checkout.routes').then((m) => m.CHECKOUT_ROUTES),
  },
  {
    path: 'orders',
    data: { noindex: true },
    canActivate: [authGuard],
    loadChildren: () => import('./features/orders/order.routes').then((m) => m.ORDER_ROUTES),
  },
  {
    path: 'payment',
    data: { noindex: true },
    canActivate: [authGuard],
    loadChildren: () => import('./features/payment/payment.routes').then((m) => m.PAYMENT_ROUTES),
  },
  {
    path: 'notifications',
    data: { noindex: true },
    canActivate: [authGuard],
    loadChildren: () =>
      import('./features/notifications/notifications.routes').then((m) => m.NOTIFICATION_ROUTES),
  },
  {
    path: 'admin',
    data: { noindex: true },
    canActivate: [authGuard, adminGuard],
    loadComponent: () =>
      import('./features/admin/admin-layout.component').then((m) => m.AdminLayoutComponent),
    children: [
      {
        path: '',
        loadChildren: () => import('./features/admin/admin.routes').then((m) => m.ADMIN_ROUTES),
      },
    ],
  },
  {
    path: 'about',
    title: 'About us',
    loadComponent: () =>
      import('./features/home/about-page.component').then((m) => m.AboutPageComponent),
  },
  {
    path: 'contact',
    title: 'Contact us',
    data: { page: 'contact', description: 'How to reach RigForge customer support.' },
    loadComponent: () => import('./features/info/info-page.component').then((m) => m.InfoPageComponent),
  },
  {
    path: 'shipping',
    title: 'Shipping policy',
    data: { page: 'shipping', description: 'How RigForge orders are dispatched and delivered across India.' },
    loadComponent: () => import('./features/info/info-page.component').then((m) => m.InfoPageComponent),
  },
  {
    path: 'returns',
    title: 'Returns and refunds',
    data: { page: 'returns', description: 'How returns, replacements and refunds work at RigForge.' },
    loadComponent: () => import('./features/info/info-page.component').then((m) => m.InfoPageComponent),
  },
  {
    path: 'privacy',
    title: 'Privacy policy',
    data: { page: 'privacy', description: 'How RigForge handles your personal data.' },
    loadComponent: () => import('./features/info/info-page.component').then((m) => m.InfoPageComponent),
  },
  {
    path: 'terms',
    title: 'Terms of use',
    data: { page: 'terms', description: 'The terms for using the RigForge store.' },
    loadComponent: () => import('./features/info/info-page.component').then((m) => m.InfoPageComponent),
  },
  {
    path: '**',
    loadChildren: () =>
      import('./features/not-found/not-found.routes').then((m) => m.NOT_FOUND_ROUTES),
  },
];
