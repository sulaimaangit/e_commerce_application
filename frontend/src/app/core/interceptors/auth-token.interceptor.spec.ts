import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { apiErrorInterceptor } from './error-handler.interceptor';
import { authTokenInterceptor } from './auth-token.interceptor';
import { AuthState } from '../services/auth-state.service';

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
});
