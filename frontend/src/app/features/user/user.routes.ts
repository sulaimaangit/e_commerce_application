import { Routes } from '@angular/router';
export const USER_ROUTES: Routes = [
 { path:'profile',loadComponent:()=>import('./user-pages').then(m=>m.ProfilePageComponent) },
 { path:'profile/edit',loadComponent:()=>import('./user-pages').then(m=>m.EditProfilePageComponent) },
 { path:'addresses',loadComponent:()=>import('./user-pages').then(m=>m.AddressesPageComponent) },
];
