import { Routes } from '@angular/router';
export const CHECKOUT_ROUTES: Routes = [
 { path:'',loadComponent:()=>import('./checkout-pages').then(m=>m.CheckoutPageComponent) },
 { path:'confirmation/:id',loadComponent:()=>import('./checkout-pages').then(m=>m.OrderConfirmationPageComponent) },
];
