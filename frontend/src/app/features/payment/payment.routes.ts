import { Routes } from '@angular/router';
export const PAYMENT_ROUTES: Routes = [
 { path:'',loadComponent:()=>import('./payment-pages').then(m=>m.PaymentPageComponent) },
 { path:'result/:orderId',loadComponent:()=>import('./payment-pages').then(m=>m.PaymentResultPageComponent) },
];
