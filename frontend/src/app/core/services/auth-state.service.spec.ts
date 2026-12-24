import { TestBed } from '@angular/core/testing';
import { tokenWith } from '../testing/tokens';
import { AuthState } from './auth-state.service';

describe('AuthState', () => {
  const session = (claims: Record<string, unknown>) => ({ id: 1, name: 'Asha Rao', email: 'asha@example.com', token: tokenWith(claims) });

  it('reads the role and the verified flag from the access token', () => {
    const state = TestBed.inject(AuthState);
    state.setSession(session({ role: 'ROLE_USER', emailVerified: false }));
    expect(state.isEmailVerified()).toBe(false);
    expect(state.isAdmin()).toBe(false);
    state.setSession(session({ role: 'ROLE_ADMIN', emailVerified: true }));
    expect(state.isEmailVerified()).toBe(true);
    expect(state.isAdmin()).toBe(true);
  });

  it('treats a token without the claim as verified, like the server does (it predates verification)', () => {
    const state = TestBed.inject(AuthState);
    state.setSession(session({ role: 'ROLE_USER' }));
    expect(state.isEmailVerified()).toBe(true);
  });

  it('only a boolean false means unverified', () => {
    const state = TestBed.inject(AuthState);
    state.setSession(session({ role: 'ROLE_USER', emailVerified: 'false' }));
    expect(state.isEmailVerified()).toBe(true);
  });

  it('survives an unreadable token without throwing', () => {
    const state = TestBed.inject(AuthState);
    state.setSession({ id: 1, name: 'A', email: 'a@example.com', token: 'not-a-jwt' });
    expect(state.isAuthenticated()).toBe(true);
    expect(state.isAdmin()).toBe(false);
    expect(state.isEmailVerified()).toBe(true);
  });

  it('a new session replaces the flag, and signing out clears it', () => {
    const state = TestBed.inject(AuthState);
    state.setSession(session({ role: 'ROLE_USER', emailVerified: false }));
    state.setSession(session({ role: 'ROLE_USER', emailVerified: true }));
    expect(state.isEmailVerified()).toBe(true);
    state.clear();
    expect(state.isAuthenticated()).toBe(false);
    expect(state.token()).toBeNull();
  });

  it('keeps a session hint while signed in and drops it on sign-out', () => {
    localStorage.removeItem('rigforge.session');
    const state = new AuthState();
    expect(state.hasSessionHint()).toBe(false);
    state.setSession({ id: 1, name: 'A', email: 'a@example.com', token: 'h.eyJyb2xlIjoiUk9MRV9VU0VSIn0.s' });
    expect(state.hasSessionHint()).toBe(true);
    expect(localStorage.getItem('rigforge.session')).toBe('1');
    state.clear();
    expect(state.hasSessionHint()).toBe(false);
  });
});
