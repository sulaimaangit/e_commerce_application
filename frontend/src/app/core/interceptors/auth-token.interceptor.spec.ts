import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { apiErrorInterceptor } from './error-handler.interceptor';
import { authTokenInterceptor } from './auth-token.interceptor';
import { AuthState } from '../services/auth-state.service';
import { ToastService } from '../services/toast.service';

describe('authTokenInterceptor', () => {
  let http: HttpClient;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authTokenInterceptor, apiErrorInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpTesting.verify());

  it('refreshes with the HttpOnly cookie and retries once using the new access token', () => {
    TestBed.inject(AuthState).setSession({
      id: 1,
      name: 'Test User',
      email: 'user@example.com',
      token: 'expired-access-token',
    });
    let response: { ok: boolean } | undefined;

    http.get<{ ok: boolean }>('/api/orders').subscribe((value) => {
      response = value;
    });

    httpTesting.expectOne('/api/orders').flush(
      { status: 401, code: 'UNAUTHORIZED' },
      { status: 401, statusText: 'Unauthorized' },
    );
    const refresh = httpTesting.expectOne('/api/auth/refresh');
    expect(refresh.request.body).toBeNull();
    expect(refresh.request.withCredentials).toBe(true);
    expect(refresh.request.headers.get('X-Requested-With')).toBe('XMLHttpRequest');
    refresh.flush({
      id: 1,
      name: 'Test User',
      email: 'user@example.com',
      token: 'new-access-token',
    });

    const retry = httpTesting.expectOne('/api/orders');
    expect(retry.request.headers.get('Authorization')).toBe('Bearer new-access-token');
    retry.flush({ ok: true });

    expect(response).toEqual({ ok: true });
    expect(TestBed.inject(AuthState).token()).toBe('new-access-token');
  });

  it('preserves the shared error response fields', () => {
    let received: unknown;
    http.get('/api/orders').subscribe({ error: (error) => (received = error) });
    httpTesting.expectOne('/api/orders').flush(
      {
        timestamp: '2026-12-20T10:00:00Z',
        status: 400,
        code: 'VALIDATION_FAILED',
        message: 'Validation failed',
        path: '/api/orders',
        traceId: 'ref-123',
        fieldErrors: [{ field: 'items', message: 'Required' }],
      },
      { status: 400, statusText: 'Bad Request' },
    );

    expect(received).toEqual({
      timestamp: '2026-12-20T10:00:00Z',
      status: 400,
      code: 'VALIDATION_FAILED',
      message: 'Validation failed',
      path: '/api/orders',
      traceId: 'ref-123',
      fieldErrors: [{ field: 'items', message: 'Required' }],
    });
    expect(received).not.toHaveProperty('fields');
    expect(TestBed.inject(ToastService).reference()).toBe('');
  });

  it('does not attach the bearer token to the public email-link endpoints', () => {
    TestBed.inject(AuthState).setSession({ id: 1, name: 'T', email: 't@example.com', token: 'stale-access-token' });
    for (const path of ['/api/auth/verify-email', '/api/auth/forgot-password', '/api/auth/reset-password', '/api/auth/confirm-email-change']) {
      http.post(path, {}).subscribe();
      const request = httpTesting.expectOne(path);
      expect(request.request.headers.has('Authorization')).toBe(false); // a stale token would turn these into a 401
      request.flush({});
    }
    http.post('/api/auth/resend-verification', {}).subscribe(); // this one does need the session
    const resend = httpTesting.expectOne('/api/auth/resend-verification');
    expect(resend.request.headers.get('Authorization')).toBe('Bearer stale-access-token');
    resend.flush({});
  });
});
