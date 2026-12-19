import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthState } from '../services/auth-state.service';

export const adminGuard: CanActivateFn = () =>
  inject(AuthState).isAdmin() ? true : inject(Router).createUrlTree(['/']);
