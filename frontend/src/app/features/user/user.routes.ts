import { Routes } from '@angular/router';
import { unsavedChangesGuard } from './account/account-page.component';

export const USER_ROUTES: Routes = [
  {
    path: 'account', title: 'Your account',
    canDeactivate: [unsavedChangesGuard],
    loadComponent: () =>
      import('./account/account-page.component').then((page) => page.AccountPageComponent),
  },
  // the old placeholder pages now live inside the account page
  { path: 'profile', redirectTo: 'account', pathMatch: 'full' },
  { path: 'profile/edit', redirectTo: 'account', pathMatch: 'full' },
  { path: 'addresses', redirectTo: 'account?section=addresses', pathMatch: 'full' },
  { path: '', redirectTo: 'account', pathMatch: 'full' },
];
