import { Injectable, computed, signal } from '@angular/core';
import { AuthResult } from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class AuthState {
  private readonly userState = signal<{
    id: number;
    name: string;
    email: string;
    token: string;
    refreshToken?: string;
    role: string | null;
  } | null>(null);
  readonly user = this.userState.asReadonly();
  readonly isAuthenticated = computed(() => !!this.userState());
  readonly isAdmin = computed(() => this.userState()?.role === 'ROLE_ADMIN');
  token(): string | null {
    return this.userState()?.token ?? null;
  }
  refreshToken(): string | null {
    return this.userState()?.refreshToken ?? null;
  }
  setSession(result: AuthResult): void {
    const user = { ...result, role: this.readRole(result.token) };
    this.userState.set(user);
  }
  /** Keeps the signed-in user in step with an edited profile, so the header changes without a reload. */
  updateProfile(changes: { name?: string; email?: string }): void {
    this.userState.update((user) => (user ? { ...user, ...changes } : user));
  }
  clear(): void {
    this.userState.set(null);
  }
  private readRole(token: string): string | null {
    try {
      return JSON.parse(atob(token.split('.')[1])).role ?? null;
    } catch {
      return null;
    }
  }
}
