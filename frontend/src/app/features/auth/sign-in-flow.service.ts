import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { AuthState } from '../../core/services/auth-state.service';
import { ToastService } from '../../core/services/toast.service';
import { CartService } from '../cart/cart.service';
import { AuthResult } from './auth.models';

/** What happens after any successful sign-in (password, registration or Google): session, guest cart, redirect. */
@Injectable({ providedIn: 'root' })
export class SignInFlow {
  private readonly auth = inject(AuthState);
  private readonly cart = inject(CartService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);

  /** Only same-site paths are followed, so a crafted returnUrl cannot send the user elsewhere. */
  static safeTarget(target: string | null | undefined): string {
    return target && target.startsWith('/') && !target.startsWith('//') && !target.includes('\\') ? target : '/';
  }

  complete(result: AuthResult, returnUrl?: string | null): Promise<void> {
    this.auth.setSession(result);
    const target = SignInFlow.safeTarget(returnUrl);
    return new Promise<void>((resolve) => {
      const finish = () => {
        void this.router.navigateByUrl(target).then(() => resolve());
      };
      this.cart.mergeGuestCart().subscribe({
        next: (failedCount) => {
          this.notifyCartMerge(failedCount);
          finish();
        },
        error: () => {
          this.toast.show('Your saved cart could not be synced. It remains saved in this browser.');
          finish();
        },
      });
    });
  }

  private notifyCartMerge(failedCount: number): void {
    if (failedCount === 0) return;
    this.toast.show(
      failedCount === 1
        ? 'One saved item could not be added; it may be unavailable.'
        : `${failedCount} saved items could not be added; they may be unavailable.`,
    );
  }
}
