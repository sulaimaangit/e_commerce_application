import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { AuthState } from '../../core/services/auth-state.service';
import { ToastService } from '../../core/services/toast.service';
import { unverifiedToken, verifiedToken } from '../../core/testing/tokens';
import { EmailVerification } from './email-verification.service';

describe('EmailVerification', () => {
  function setup() {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([apiErrorInterceptor])), provideHttpClientTesting()],
    });
    TestBed.inject(AuthState).setSession({ id: 5, name: 'Asha', email: 'asha@example.com', token: unverifiedToken });
    return { service: TestBed.inject(EmailVerification), http: TestBed.inject(HttpTestingController), toast: TestBed.inject(ToastService) };
  }
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    TestBed.inject(HttpTestingController).verify();
    vi.useRealTimers();
  });

  it('asks for another email and starts the cooldown the server announced', () => {
    const { service, http, toast } = setup();
    service.resend();
    expect(service.sending()).toBe(true);
    http.expectOne('/api/auth/resend-verification').flush({ alreadyVerified: false, cooldownSeconds: 60 });
    expect(service.sending()).toBe(false);
    expect(service.cooldown()).toBe(60);
    expect(toast.message()).toContain('Verification email sent');
    vi.advanceTimersByTime(1000);
    expect(service.cooldown()).toBe(59);
    vi.advanceTimersByTime(59_000);
    expect(service.cooldown()).toBe(0);
  });

  it('does nothing while a request is in flight or the cooldown runs', () => {
    const { service, http } = setup();
    service.resend();
    service.resend(); // in flight
    http.expectOne('/api/auth/resend-verification').flush({ alreadyVerified: false, cooldownSeconds: 60 });
    service.resend(); // cooling down
    http.expectNone('/api/auth/resend-verification');
  });

  it('on a 429 starts the cooldown from the seconds in the server message', () => {
    const { service, http, toast } = setup();
    service.resend();
    http.expectOne('/api/auth/resend-verification').flush(
      { status: 429, code: 'RATE_LIMITED', message: 'A verification email was just sent. You can ask for another in 42 seconds.', fieldErrors: [] },
      { status: 429, statusText: 'Too Many Requests' },
    );
    expect(service.cooldown()).toBe(42);
    expect(toast.message()).toContain('42 seconds');
    expect(service.sending()).toBe(false);
  });

  it('an already-verified answer refreshes the session instead of sending anything', () => {
    const { service, http, toast } = setup();
    service.resend();
    http.expectOne('/api/auth/resend-verification').flush({ alreadyVerified: true, cooldownSeconds: 0 });
    expect(toast.message()).toContain('already verified');
    expect(service.cooldown()).toBe(0);
    http.expectOne('/api/auth/refresh').flush({ id: 5, name: 'Asha', email: 'asha@example.com', token: verifiedToken });
    expect(TestBed.inject(AuthState).isEmailVerified()).toBe(true);
  });

  it('refreshSession swaps in the token that carries the new flag', () => {
    const { service, http } = setup();
    expect(TestBed.inject(AuthState).isEmailVerified()).toBe(false);
    service.refreshSession().subscribe();
    const request = http.expectOne('/api/auth/refresh');
    expect(request.request.headers.get('X-Requested-With')).toBe('XMLHttpRequest');
    request.flush({ id: 5, name: 'Asha', email: 'asha@example.com', token: verifiedToken });
    expect(TestBed.inject(AuthState).isEmailVerified()).toBe(true);
  });
});
