import { Routes } from '@angular/router';
export const ADMIN_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./admin-dashboard-page.component').then((page) => page.AdminDashboardPageComponent),
  },
  {
    path: 'products',
    loadComponent: () =>
      import('./admin-products-page.component').then((page) => page.AdminProductsPageComponent),
  },
  {
    path: 'products/new',
    loadComponent: () =>
      import('./admin-product-form-page.component').then(
        (page) => page.AdminProductFormPageComponent,
      ),
  },
  {
    path: 'products/:id/edit',
    loadComponent: () =>
      import('./admin-product-form-page.component').then(
        (page) => page.AdminProductFormPageComponent,
      ),
  },
  {
    path: 'catalog',
    loadComponent: () =>
      import('./admin-catalog-setup-page.component').then(
        (page) => page.AdminCatalogSetupPageComponent,
      ),
  },
  {
    path: 'categories/new',
    redirectTo: 'catalog',
  },
  {
    path: 'inventory',
    loadComponent: () =>
      import('./admin-inventory-page.component').then((page) => page.AdminInventoryPageComponent),
  },
  {
    path: 'orders',
    loadComponent: () =>
      import('./admin-orders-page.component').then((page) => page.AdminOrdersPageComponent),
  },
  {
    path: 'orders/:id',
    loadComponent: () =>
      import('./admin-order-detail-page.component').then(
        (page) => page.AdminOrderDetailPageComponent,
      ),
  },
  {
    path: 'users',
    loadComponent: () =>
      import('./admin-users-page.component').then((page) => page.AdminUsersPageComponent),
  },
  {
    path: 'users/:id',
    loadComponent: () =>
      import('./admin-user-detail-page.component').then(
        (page) => page.AdminUserDetailPageComponent,
      ),
  },
  {
    path: 'sales',
    loadComponent: () =>
      import('./admin-sales-page.component').then((page) => page.AdminSalesPageComponent),
  },
];
