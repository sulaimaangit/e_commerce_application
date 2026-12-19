import { Routes } from '@angular/router';
export const ADMIN_ROUTES: Routes = [
 { path:'',loadComponent:()=>import('./admin-pages').then(m=>m.AdminDashboardPageComponent) },
 { path:'products',loadComponent:()=>import('./admin-products-page.component').then(m=>m.AdminProductsPageComponent) },
 { path:'products/new',loadComponent:()=>import('./admin-product-form-page.component').then(m=>m.AdminProductFormPageComponent) },
 { path:'inventory',loadComponent:()=>import('./admin-inventory-page.component').then(m=>m.AdminInventoryPageComponent) },
 { path:'orders',loadComponent:()=>import('./admin-orders-page.component').then(m=>m.AdminOrdersPageComponent) },
 { path:'sales',loadComponent:()=>import('./admin-pages').then(m=>m.AdminSalesPageComponent) },
];
