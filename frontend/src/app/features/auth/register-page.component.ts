import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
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
  selector: 'app-register-page',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './register-page.component.html',
  styleUrl: './register-page.component.scss',
})
export class RegisterPageComponent {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(AuthService);
  private readonly auth = inject(AuthState);
  private readonly router = inject(Router);
  private readonly cart = inject(CartService);
  private readonly toast = inject(ToastService);
  readonly pending = signal(false);
  readonly error = signal('');
  readonly showPassword = signal(false);
  readonly form = this.fb.nonNullable.group({
    name: ['', Validators.required],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(8)]],
  });
  showError(name: 'name' | 'email' | 'password'): boolean {
    const c = this.form.controls[name];
    return c.invalid && (c.touched || c.dirty);
  }
  fieldError(name: 'name' | 'email' | 'password', fallback: string): string {
    return serverFieldError(this.form.controls[name], fallback);
  }
  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.pending()) return;
    clearApiFieldErrors(this.form);
    this.pending.set(true);
    this.service.register(this.form.getRawValue()).subscribe({
      next: (result) => {
        this.auth.setSession(result);
        this.cart.mergeGuestCart().subscribe({
          next: (failedCount) => {
            this.notifyCartMerge(failedCount);
            this.finishSignIn();
          },
          error: () => {
            this.toast.show('Your saved cart could not be synced. It remains saved in this browser.');
            this.finishSignIn();
          },
        });
      },
      error: (e) => {
        const mapped = applyApiFieldErrors(this.form, e);
        this.error.set(mapped ? '' : apiErrorMessage(e, 'We could not create your account.'));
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

  private finishSignIn(): void {
    this.pending.set(false);
    void this.router.navigateByUrl('/');
  }
}
