import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { AuthState } from '../../core/services/auth-state.service';
import { unverifiedToken, verifiedToken } from '../../core/testing/tokens';
import { ConfirmEmailChangePageComponent } from './confirm-email-change-page.component';
import { ForgotPasswordPageComponent } from './forgot-password-page.component';
import { ResetPasswordPageComponent } from './reset-password-page.component';
import { VerifyEmailPageComponent } from './verify-email-page.component';

function configure(query: Record<string, string> = {}, signedIn: string | null = null) {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(withInterceptors([apiErrorInterceptor])),
      provideHttpClientTesting(),
      provideRouter([]),
      { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(query) } } },
    ],
  });
  const auth = TestBed.inject(AuthState);
  if (signedIn) auth.setSession({ id: 5, name: 'Asha', email: 'asha@example.com', token: signedIn });
  return { auth, http: TestBed.inject(HttpTestingController) };
}
const apiError = (status: number, code: string, message: string) =>
  [{ status, code, message, fieldErrors: [] }, { status, statusText: 'Error' }] as const;
const text = (el: HTMLElement) => el.textContent?.replace(/\s+/g, ' ') ?? '';
afterEach(() => TestBed.inject(HttpTestingController).verify());

describe('VerifyEmailPageComponent', () => {
  it('redeems the token from the link and says the address is verified', () => {
    const { http } = configure({ token: 'abc_DEF-123' });
    const fixture = TestBed.createComponent(VerifyEmailPageComponent);
    fixture.detectChanges();
    expect(text(fixture.nativeElement)).toContain('Verifying your email');
    const request = http.expectOne('/api/auth/verify-email');
    expect(request.request.body).toEqual({ token: 'abc_DEF-123' });
    request.flush({ verified: true, email: 'asha@example.com' });
    fixture.detectChanges();
    expect(text(fixture.nativeElement)).toContain('Your email is verified');
    expect(text(fixture.nativeElement)).toContain('asha@example.com is confirmed');
    expect(text(fixture.nativeElement)).toContain('Sign in'); // signed out: offer to sign in
  });

  it('when signed in, refreshes the session so ordering works straight away', () => {
    const { auth, http } = configure({ token: 'abc' }, unverifiedToken);
    const fixture = TestBed.createComponent(VerifyEmailPageComponent);
    fixture.detectChanges();
    http.expectOne('/api/auth/verify-email').flush({ verified: true, email: 'asha@example.com' });
    http.expectOne('/api/auth/refresh').flush({ id: 5, name: 'Asha', email: 'asha@example.com', token: verifiedToken });
    fixture.detectChanges();
    expect(auth.isEmailVerified()).toBe(true);
    expect(text(fixture.nativeElement)).not.toContain('Sign in');
  });

  it('explains an expired, used or unknown link and offers a new one to a signed-in user', () => {
    const { http } = configure({ token: 'old' }, unverifiedToken);
    const fixture = TestBed.createComponent(VerifyEmailPageComponent);
    fixture.detectChanges();
    http.expectOne('/api/auth/verify-email').flush(...apiError(400, 'INVALID_TOKEN', 'This link is invalid or has expired.'));
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(text(el)).toContain("This link can't be used");
    expect(text(el)).toContain('invalid, has expired, or was already used');
    [...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Send me a new link'))!.click();
    http.expectOne('/api/auth/resend-verification').flush({ alreadyVerified: false, cooldownSeconds: 60 });
    fixture.detectChanges();
    expect(text(el)).toContain('Send again in 60s');
  });

  it('tells a signed-out user to sign in to get a new link', () => {
    const { http } = configure({ token: 'old' });
    const fixture = TestBed.createComponent(VerifyEmailPageComponent);
    fixture.detectChanges();
    http.expectOne('/api/auth/verify-email').flush(...apiError(400, 'INVALID_TOKEN', 'x'));
    fixture.detectChanges();
    expect(text(fixture.nativeElement)).toContain('Sign in to get a new link');
  });

  it('a link without a token never calls the server', () => {
    const { http } = configure({});
    const fixture = TestBed.createComponent(VerifyEmailPageComponent);
    fixture.detectChanges();
    http.expectNone('/api/auth/verify-email');
    expect(text(fixture.nativeElement)).toContain('incomplete');
  });
});

describe('ForgotPasswordPageComponent', () => {
  function setup() {
    const ctx = configure();
    const fixture = TestBed.createComponent(ForgotPasswordPageComponent);
    fixture.detectChanges();
    return { ...ctx, fixture, c: fixture.componentInstance, el: fixture.nativeElement as HTMLElement };
  }

  it('sends the normalised address and shows the same neutral message', () => {
    const { fixture, c, http, el } = setup();
    c.form.setValue({ email: '  Asha@Example.COM ' });
    c.submit();
    const request = http.expectOne('/api/auth/forgot-password');
    expect(request.request.body).toEqual({ email: 'asha@example.com' });
    request.flush({ message: 'If an account exists...' });
    fixture.detectChanges();
    expect(text(el)).toContain('If an account exists for asha@example.com');
    expect(text(el)).toContain('30 minutes');
    expect(text(el)).not.toContain('No account'); // never reveals whether the address is registered
  });

  it('refuses a malformed address without calling the server, and shows why', () => {
    const { fixture, c, http, el } = setup();
    c.form.setValue({ email: 'not-an-email' });
    c.submit();
    http.expectNone('/api/auth/forgot-password');
    fixture.detectChanges();
    expect(text(el)).toContain('valid email address');
    c.form.setValue({ email: '' });
    c.submit();
    http.expectNone('/api/auth/forgot-password');
  });

  it('shows a rate-limit or network problem instead of pretending it worked', () => {
    const { fixture, c, http, el } = setup();
    c.form.setValue({ email: 'asha@example.com' });
    c.submit();
    http.expectOne('/api/auth/forgot-password').flush(...apiError(429, 'RATE_LIMITED', 'Too many attempts. Please wait a moment and try again.'));
    fixture.detectChanges();
    expect(text(el)).toContain('Too many attempts');
    expect(c.sent()).toBe(false);
    expect(c.pending()).toBe(false);
  });

  it('lets the user try a different address', () => {
    const { fixture, c, http, el } = setup();
    c.form.setValue({ email: 'asha@example.com' });
    c.submit();
    http.expectOne('/api/auth/forgot-password').flush({ message: 'ok' });
    fixture.detectChanges();
    [...el.querySelectorAll('button')].find((b) => b.textContent?.includes('different address'))!.click();
    fixture.detectChanges();
    expect(el.querySelector('form')).not.toBeNull();
  });
});

describe('ResetPasswordPageComponent', () => {
  function setup(query: Record<string, string> = { token: 'reset_tok-1' }, signedIn: string | null = null) {
    const ctx = configure(query, signedIn);
    const fixture = TestBed.createComponent(ResetPasswordPageComponent);
    fixture.detectChanges();
    return { ...ctx, fixture, c: fixture.componentInstance, el: fixture.nativeElement as HTMLElement };
  }

  it('changes the password with the token from the link, then signs this browser out', () => {
    const { auth, fixture, c, http, el } = setup({ token: 'reset_tok-1' }, verifiedToken);
    c.form.setValue({ newPassword: 'BrandNew123', confirm: 'BrandNew123' });
    c.submit();
    const request = http.expectOne('/api/auth/reset-password');
    expect(request.request.body).toEqual({ token: 'reset_tok-1', newPassword: 'BrandNew123' });
    request.flush({ message: 'done' });
    fixture.detectChanges();
    expect(text(el)).toContain('Password changed');
    expect(text(el)).toContain('signed out everywhere');
    expect(auth.isAuthenticated()).toBe(false); // the server revoked every session
  });

  it('enforces the password rules and a matching confirmation before calling the server', () => {
    const { fixture, c, http, el } = setup();
    for (const weak of ['short1', 'nodigitsatall', '12345678', `${'x'.repeat(73)}1`]) {
      c.form.setValue({ newPassword: weak, confirm: weak });
      c.submit();
    }
    c.form.setValue({ newPassword: 'BrandNew123', confirm: 'Different123' });
    c.submit();
    fixture.detectChanges();
    http.expectNone('/api/auth/reset-password');
    expect(text(el)).toContain("passwords don't match");
  });

  it('explains an expired or used link and sends the user to request a new one', () => {
    const { fixture, c, http, el } = setup();
    c.form.setValue({ newPassword: 'BrandNew123', confirm: 'BrandNew123' });
    c.submit();
    http.expectOne('/api/auth/reset-password').flush(...apiError(400, 'INVALID_TOKEN', 'This link is invalid or has expired.'));
    fixture.detectChanges();
    expect(text(el)).toContain("This link can't be used");
    expect(text(el)).toContain('expire after 30 minutes');
    expect(el.querySelector('a[href="/auth/forgot-password"]')).not.toBeNull();
  });

  it('shows the server\'s password-policy message under the field', () => {
    const { fixture, c, http, el } = setup();
    c.form.setValue({ newPassword: 'BrandNew123', confirm: 'BrandNew123' });
    c.submit();
    http.expectOne('/api/auth/reset-password').flush(
      { status: 400, code: 'VALIDATION_FAILED', message: 'x', fieldErrors: [{ field: 'newPassword', message: 'Password is too common' }] },
      { status: 400, statusText: 'Bad Request' },
    );
    fixture.detectChanges();
    expect(text(el)).toContain('Password is too common');
  });

  it('a link without a token goes straight to "request a new link"', () => {
    const { http, el } = setup({});
    http.expectNone('/api/auth/reset-password');
    expect(text(el)).toContain('incomplete');
    expect(el.querySelector('a[href="/auth/forgot-password"]')).not.toBeNull();
  });
});

describe('ConfirmEmailChangePageComponent', () => {
  function setup(query: Record<string, string> = { token: 'chg_tok' }, signedIn: string | null = verifiedToken) {
    const ctx = configure(query, signedIn);
    const fixture = TestBed.createComponent(ConfirmEmailChangePageComponent);
    fixture.detectChanges();
    return { ...ctx, fixture, el: fixture.nativeElement as HTMLElement };
  }

  it('confirms the change, shows the new address and signs this browser out', () => {
    const { auth, fixture, http, el } = setup();
    http.expectOne('/api/auth/confirm-email-change').flush({ email: 'new@example.com' });
    fixture.detectChanges();
    expect(text(el)).toContain('Your email address has been changed');
    expect(text(el)).toContain('new@example.com');
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('explains a used or expired link without touching the session', () => {
    const { auth, fixture, http, el } = setup();
    http.expectOne('/api/auth/confirm-email-change').flush(...apiError(400, 'INVALID_TOKEN', 'x'));
    fixture.detectChanges();
    expect(text(el)).toContain("This link can't be used");
    expect(text(el)).toContain('has not changed');
    expect(auth.isAuthenticated()).toBe(true);
  });

  it('says so when the new address was taken in the meantime', () => {
    const { fixture, http, el } = setup();
    http.expectOne('/api/auth/confirm-email-change').flush(...apiError(409, 'CONFLICT', 'An account with this email already exists'));
    fixture.detectChanges();
    expect(text(el)).toContain('now in use by another account');
  });

  it('a link without a token never calls the server', () => {
    const { http, el } = setup({});
    http.expectNone('/api/auth/confirm-email-change');
    expect(text(el)).toContain('incomplete');
  });
});
