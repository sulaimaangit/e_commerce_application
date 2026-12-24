import { Routes } from '@angular/router';
import { guestGuard } from '../../core/guards/guest.guard';

export const AUTH_ROUTES: Routes = [
  {
    path: 'login', title: 'Sign in',
    canActivate: [guestGuard],
    loadComponent: () => import('./login-page.component').then((m) => m.LoginPageComponent),
  },
  {
    path: 'register', title: 'Create an account',
    canActivate: [guestGuard],
    loadComponent: () => import('./register-page.component').then((m) => m.RegisterPageComponent),
  },
  {
    path: 'forgot-password', title: 'Forgot password',
    canActivate: [guestGuard],
    loadComponent: () =>
      import('./forgot-password-page.component').then((page) => page.ForgotPasswordPageComponent),
  },
  // The pages below are opened from emails, signed in or not, so there is no guest guard.
  {
    path: 'verify-email', title: 'Verify your email',
    loadComponent: () =>
      import('./verify-email-page.component').then((page) => page.VerifyEmailPageComponent),
  },
  {
    path: 'reset-password', title: 'Reset password',
    loadComponent: () =>
      import('./reset-password-page.component').then((page) => page.ResetPasswordPageComponent),
  },
  {
    path: 'confirm-email-change', title: 'Confirm email change',
    loadComponent: () =>
      import('./confirm-email-change-page.component').then(
        (page) => page.ConfirmEmailChangePageComponent,
      ),
  },
];
