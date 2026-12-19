import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from './auth.service';
import { AuthState } from '../../core/services/auth-state.service';

@Component({
  selector: 'app-login-page',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="auth-wrap container">
    <div class="auth-photo">
      <span class="eyebrow">Welcome back</span>
      <h1>A good day<br />starts here.</h1>
      <p>Sign in to pick up where you left off.</p>
    </div>
    <form class="auth-form" [formGroup]="form" (ngSubmit)="submit()">
      <span class="eyebrow">Your account</span>
      <h2>Sign in</h2>
      @if (error()) {
        <div class="alert" role="alert">{{ error() }}</div>
      }
      <label
        >Email address<input
          type="email"
          formControlName="email"
          autocomplete="email"
          inputmode="email"
          [attr.aria-invalid]="showError('email')"
      /></label>
      @if (showError('email')) {
        <small class="error-text">Enter a valid email address.</small>
      }
      <label
        >Password<span class="password-field"
          ><input
            [type]="showPassword() ? 'text' : 'password'"
            formControlName="password"
            autocomplete="current-password"
          /><button type="button" class="show-button" (click)="showPassword.update((v) => !v)">
            {{ showPassword() ? 'Hide' : 'Show' }}
          </button></span
        ></label
      >
      @if (showError('password')) {
        <small class="error-text">Password is required.</small>
      }
      <a class="forgot" routerLink="/auth/forgot-password">Forgot password?</a
      ><button class="button submit" type="submit" [disabled]="form.invalid || pending()">
        {{ pending() ? 'Signing in…' : 'Sign in' }}
      </button>
      <p class="switch">
        New to Field & Form? <a routerLink="/auth/register">Create an account</a>
      </p>
    </form>
  </section>`,
  styles: [
    `
      .auth-wrap {
        display: grid;
        max-width: 62rem;
        min-height: 36rem;
        margin-top: 2rem;
        overflow: hidden;
        border-radius: 1.5rem;
        background: #fff;
        border: 1px solid var(--line);
      }
      .auth-photo {
        min-height: 13rem;
        padding: 2rem;
        background: linear-gradient(145deg, #e3eadf, #c8d3c2);
        display: flex;
        flex-direction: column;
        justify-content: end;
      }
      .auth-photo h1 {
        font:
          400 clamp(2rem, 6vw, 3.3rem)/1 Georgia,
          serif;
        letter-spacing: -0.05em;
        margin: 0.8rem 0;
      }
      .auth-photo p {
        margin: 0;
        color: #566458;
      }
      .auth-form {
        padding: 2rem;
        display: flex;
        flex-direction: column;
        gap: 0.7rem;
        max-width: 30rem;
        width: 100%;
        margin: auto;
      }
      .auth-form h2 {
        font-size: 1.8rem;
        letter-spacing: -0.05em;
        margin: 0.1rem 0 0.6rem;
      }
      .auth-form label {
        font-size: 0.87rem;
        font-weight: 700;
        display: grid;
        gap: 0.4rem;
        margin-top: 0.5rem;
      }
      .auth-form input {
        min-height: 2.9rem;
        border: 1px solid #cbd2c8;
        border-radius: 0.6rem;
        padding: 0.7rem;
        background: white;
      }
      .password-field {
        display: flex;
        position: relative;
      }
      .password-field input {
        width: 100%;
        padding-right: 4rem;
      }
      .show-button {
        position: absolute;
        right: 0.65rem;
        top: 50%;
        transform: translateY(-50%);
        border: 0;
        background: none;
        color: var(--brand);
        font-weight: 700;
        cursor: pointer;
      }
      .forgot {
        align-self: end;
        color: var(--brand);
        font-size: 0.84rem;
      }
      .submit {
        width: 100%;
        margin-top: 0.6rem;
      }
      .switch {
        text-align: center;
        color: var(--muted);
        font-size: 0.88rem;
      }
      .switch a {
        color: var(--brand);
        font-weight: 700;
      }
      .alert {
        padding: 0.8rem;
        border-radius: 0.6rem;
        background: #fff0ed;
        color: #8f2822;
        font-size: 0.88rem;
      }
      @media (min-width: 700px) {
        .auth-wrap {
          grid-template-columns: 1fr 1fr;
          margin-top: 4rem;
        }
        .auth-photo {
          min-height: 34rem;
          padding: 3rem;
        }
        .auth-form {
          padding: 3rem;
        }
      }
    `,
  ],
})
export class LoginPageComponent {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);
  private readonly auth = inject(AuthState);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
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
  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.pending()) return;
    this.pending.set(true);
    this.error.set('');
    this.authService.login(this.form.getRawValue()).subscribe({
      next: (result) => {
        this.auth.setSession(result);
        this.pending.set(false);
        const target = this.route.snapshot.queryParamMap.get('returnUrl') || '/';
        void this.router.navigateByUrl(target.startsWith('/') ? target : '/');
      },
      error: (e) => {
        this.error.set(e.message || 'We could not sign you in. Check your details and try again.');
        this.pending.set(false);
      },
    });
  }
}
