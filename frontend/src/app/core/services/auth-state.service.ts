import { Injectable, computed, signal } from '@angular/core';
import { AuthResult } from '../models/api.models';

/**
 * Set while this browser has (or recently had) a session. The refresh token is an HttpOnly cookie the app
 * cannot read, so this flag is how start-up knows whether restoring a session is worth a request; without
 * it every anonymous visit would make a refresh call that fails with 401. It holds no token or user data.
 */
const SESSION_HINT_KEY = 'rigforge.session';

@Injectable({ providedIn: 'root' })
export class AuthState {
  private readonly userState = signal<{
    id: number;
    name: string;
    email: string;
    token: string;
    refreshToken?: string;
    role: string | null;
    emailVerified: boolean;
  } | null>(null);
  readonly user = this.userState.asReadonly();
  readonly isAuthenticated = computed(() => !!this.userState());
  readonly isAdmin = computed(() => this.userState()?.role === 'ROLE_ADMIN');
  /**
   * Whether the signed-in user has verified their email address (needed to place orders). It comes from the access
   * token, so it changes when the session is refreshed after verifying. A token without the claim (issued before
   * verification existed) counts as verified, matching what the server does.
   */
  readonly isEmailVerified = computed(() => this.userState()?.emailVerified ?? true);
  token(): string | null {
    return this.userState()?.token ?? null;
  }
  refreshToken(): string | null {
    return this.userState()?.refreshToken ?? null;
  }
  setSession(result: AuthResult): void {
    const claims = this.readClaims(result.token);
    const user = {
      ...result,
      role: typeof claims['role'] === 'string' ? (claims['role'] as string) : null,
      emailVerified: claims['emailVerified'] !== false,
    };
    this.userState.set(user);
    writeHint(true);
  }
  /** Whether a session may exist in this browser and is worth restoring at start-up. */
  hasSessionHint(): boolean {
    try {
      return localStorage.getItem(SESSION_HINT_KEY) === '1';
    } catch {
      return true; // storage blocked: fall back to always trying, as before
    }
  }
  /** Keeps the signed-in user in step with an edited profile, so the header changes without a reload. */
  updateProfile(changes: { name?: string; email?: string }): void {
    this.userState.update((user) => (user ? { ...user, ...changes } : user));
  }
  clear(): void {
    this.userState.set(null);
    writeHint(false);
  }
  private readClaims(token: string): Record<string, unknown> {
    try {
      const claims: unknown = JSON.parse(atob(token.split('.')[1]));
      return typeof claims === 'object' && claims !== null ? (claims as Record<string, unknown>) : {};
    } catch {
      return {};
    }
  }
}

function writeHint(present: boolean): void {
  try {
    if (present) localStorage.setItem(SESSION_HINT_KEY, '1');
    else localStorage.removeItem(SESSION_HINT_KEY);
  } catch {
    // storage unavailable (private mode, blocked): start-up then always tries to restore
  }
}
