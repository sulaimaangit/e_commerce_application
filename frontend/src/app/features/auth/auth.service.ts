import { Injectable, inject } from '@angular/core';
import { Observable, finalize, shareReplay } from 'rxjs';
import { ApiClient } from '../../core/services/api-client.service';
import { AuthState } from '../../core/services/auth-state.service';
import { AuthResult, LoginPayload, RegisterPayload } from '../../core/models/api.models';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly api = inject(ApiClient);
  private readonly authState = inject(AuthState);
  private refreshInFlight: Observable<AuthResult> | null = null;
  login(payload: LoginPayload) {
    return this.api.post<AuthResult>('/auth/login', payload, { withCredentials: true });
  }
  register(payload: RegisterPayload) {
    return this.api.post<AuthResult>('/auth/register', payload, { withCredentials: true });
  }
  refresh(): Observable<AuthResult> {
    if (this.refreshInFlight) return this.refreshInFlight;
    const refreshToken = this.authState.refreshToken();
    const request = this.api.post<AuthResult>(
      '/auth/refresh',
      refreshToken ? { refreshToken } : null,
      refreshToken
        ? { withCredentials: true }
        : { withCredentials: true, headers: { 'X-Requested-With': 'XMLHttpRequest' } },
    ).pipe(
      finalize(() => {
        this.refreshInFlight = null;
      }),
      shareReplay({ bufferSize: 1, refCount: false }),
    );
    this.refreshInFlight = request;
    return request;
  }
  logout() {
    const refreshToken = this.authState.refreshToken();
    return this.api.post<void>(
      '/auth/logout',
      refreshToken ? { refreshToken } : null,
      { withCredentials: true },
    );
  }
  /** Signs in with a Google ID token; the response is the same as a password login. */
  google(idToken: string) {
    return this.api.post<AuthResult>('/auth/google', { idToken }, { withCredentials: true });
  }
  /** Which sign-in options this deployment offers. */
  config() {
    return this.api.get<{ googleEnabled: boolean; googleClientId: string }>('/auth/config');
  }
  /** Redeems the link from the verification email (public: it is opened from an email). */
  verifyEmail(token: string) {
    return this.api.post<{ verified: boolean; email: string }>('/auth/verify-email', { token });
  }
  /** Sends the signed-in user another verification email. */
  resendVerification() {
    return this.api.post<{ alreadyVerified: boolean; cooldownSeconds: number }>('/auth/resend-verification', {});
  }
  /** Always succeeds (200) whether or not the address has an account, so it cannot be used to find accounts. */
  forgotPassword(email: string) {
    return this.api.post<{ message: string }>('/auth/forgot-password', { email });
  }
  resetPassword(token: string, newPassword: string) {
    return this.api.post<{ message: string }>('/auth/reset-password', { token, newPassword });
  }
  /** Completes an email change from the link sent to the new address. */
  confirmEmailChange(token: string) {
    return this.api.post<{ email: string }>('/auth/confirm-email-change', { token });
  }
  me() {
    return this.api.get<AuthResult>('/auth/me');
  }
}
