import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from './auth.service';
import { AuthState } from '../../core/services/auth-state.service';
import {
  apiErrorMessage,
  applyApiFieldErrors,
  clearApiFieldErrors,
  serverFieldError,
} from '../../core/forms/api-field-errors';
import { CartService } from '../cart/cart.service';
import { ToastService } from '../../core/services/toast.service';

@Component({
  selector: 'app-login-page',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './login-page.component.html',
  styleUrl: './login-page.component.scss',
})
export class LoginPageComponent {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);
  private readonly auth = inject(AuthState);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly cart = inject(CartService);
  private readonly toast = inject(ToastService);
  readonly pending = signal(false);
  readonly error = signal('');
  readonly showPassword = signal(false);
  readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });
  showError(name: 'email' | 'password'): boolean {
    const control = this.form.controls[name];
    return control.invalid && (control.touched || control.dirty);
  }
  fieldError(name: 'email' | 'password', fallback: string): string {
    return serverFieldError(this.form.controls[name], fallback);
  }
  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.pending()) return;
    clearApiFieldErrors(this.form);
    this.pending.set(true);
    this.error.set('');
    this.authService.login(this.form.getRawValue()).subscribe({
      next: (result) => {
        this.auth.setSession(result);
        const target = this.route.snapshot.queryParamMap.get('returnUrl') || '/';
        this.cart.mergeGuestCart().subscribe({
          next: (failedCount) => {
            this.notifyCartMerge(failedCount);
            this.finishSignIn(target.startsWith('/') ? target : '/');
          },
          error: () => {
            this.toast.show('Your saved cart could not be synced. It remains saved in this browser.');
            this.finishSignIn(target.startsWith('/') ? target : '/');
          },
        });
      },
      error: (e) => {
        const mapped = applyApiFieldErrors(this.form, e);
        this.error.set(
          mapped
            ? ''
            : apiErrorMessage(e, 'We could not sign you in. Check your details and try again.'),
        );
        this.pending.set(false);
      },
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

  private finishSignIn(target: string): void {
    this.pending.set(false);
    void this.router.navigateByUrl(target);
  }
}
