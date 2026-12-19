import { Routes } from '@angular/router';
export const USER_ROUTES: Routes = [
  {
    path: 'profile',
    loadComponent: () =>
      import('./profile-page.component').then((page) => page.ProfilePageComponent),
  },
  {
    path: 'profile/edit',
    loadComponent: () =>
      import('./edit-profile-page.component').then((page) => page.EditProfilePageComponent),
  },
  {
    path: 'addresses',
    loadComponent: () =>
      import('./addresses-page.component').then((page) => page.AddressesPageComponent),
  },
];
