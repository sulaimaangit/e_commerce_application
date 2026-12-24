import { Routes } from '@angular/router';
export const ADMIN_ROUTES: Routes = [
  {
    path: '', title: 'Admin dashboard',
    loadComponent: () =>
      import('./admin-dashboard-page.component').then((page) => page.AdminDashboardPageComponent),
  },
  {
    path: 'products', title: 'Admin · Products',
    loadComponent: () =>
      import('./admin-products-page.component').then((page) => page.AdminProductsPageComponent),
  },
  {
    path: 'products/new', title: 'Admin · New product',
    loadComponent: () =>
      import('./admin-product-form-page.component').then(
        (page) => page.AdminProductFormPageComponent,
      ),
  },
  {
    path: 'products/:id/edit', title: 'Admin · Edit product',
    loadComponent: () =>
      import('./admin-product-form-page.component').then(
        (page) => page.AdminProductFormPageComponent,
      ),
  },
  {
    path: 'catalog', title: 'Admin · Catalogue',
    loadComponent: () =>
      import('./admin-catalog-setup-page.component').then(
        (page) => page.AdminCatalogSetupPageComponent,
      ),
  },
  {
    path: 'categories/new', title: 'Admin · New category',
    redirectTo: 'catalog',
  },
  {
    path: 'inventory', title: 'Admin · Inventory',
    loadComponent: () =>
      import('./admin-inventory-page.component').then((page) => page.AdminInventoryPageComponent),
  },
  {
    path: 'orders', title: 'Admin · Orders',
    loadComponent: () =>
      import('./admin-orders-page.component').then((page) => page.AdminOrdersPageComponent),
  },
  {
    path: 'orders/:id', title: 'Admin · Order',
    loadComponent: () =>
      import('./admin-order-detail-page.component').then(
        (page) => page.AdminOrderDetailPageComponent,
      ),
  },
  {
    path: 'users', title: 'Admin · Users',
    loadComponent: () =>
      import('./admin-users-page.component').then((page) => page.AdminUsersPageComponent),
  },
  {
    path: 'users/:id', title: 'Admin · User',
    loadComponent: () =>
      import('./admin-user-detail-page.component').then(
        (page) => page.AdminUserDetailPageComponent,
      ),
  },
  {
    path: 'sales', title: 'Admin · Sales',
    loadComponent: () =>
      import('./admin-sales-page.component').then((page) => page.AdminSalesPageComponent),
  },
];
