import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthState } from '../services/auth-state.service';

export const guestGuard: CanActivateFn = () =>
  inject(AuthState).isAuthenticated() ? inject(Router).createUrlTree(['/']) : true;
