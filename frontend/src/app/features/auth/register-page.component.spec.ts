import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { AuthState } from '../../core/services/auth-state.service';
import { ToastService } from '../../core/services/toast.service';
import { unverifiedToken } from '../../core/testing/tokens';
import { RegisterPageComponent } from './register-page.component';

describe('RegisterPageComponent', () => {
  function setup() {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([apiErrorInterceptor])), provideHttpClientTesting(), provideRouter([])],
    });
    vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const fixture = TestBed.createComponent(RegisterPageComponent);
    fixture.detectChanges();
    // the Google button asks which sign-in options exist; Google is disabled here
    TestBed.inject(HttpTestingController).match('/api/auth/config').forEach((r) => r.flush({ googleEnabled: false, googleClientId: '' }));
    fixture.detectChanges();
    return { fixture, c: fixture.componentInstance, http: TestBed.inject(HttpTestingController), el: fixture.nativeElement as HTMLElement };
  }
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('sends a trimmed, lower-cased email, signs the user in unverified and tells them to check their inbox', async () => {
    const { c, http } = setup();
    c.form.setValue({ name: '  Asha Rao ', email: '  Asha.Rao@Example.COM ', password: 'StrongPass123' });
    c.submit();
    const request = http.expectOne('/api/auth/register');
    expect(request.request.body).toEqual({ name: 'Asha Rao', email: 'asha.rao@example.com', password: 'StrongPass123' });
    request.flush({ id: 5, name: 'Asha Rao', email: 'asha.rao@example.com', token: unverifiedToken, emailVerified: false }, { status: 201, statusText: 'Created' });
    // signing in merges the (empty) guest cart
    await Promise.resolve();
    expect(TestBed.inject(AuthState).isAuthenticated()).toBe(true);
    expect(TestBed.inject(AuthState).isEmailVerified()).toBe(false);
    expect(TestBed.inject(ToastService).message()).toContain('Verify it to place orders');
  });

  it('rejects malformed and overlong addresses before calling the server, with a clear message', () => {
    const { fixture, c, http, el } = setup();
    for (const bad of ['plain', 'a@b', `${'a'.repeat(250)}@example.com`]) {
      c.form.setValue({ name: 'Asha', email: bad, password: 'StrongPass123' });
      c.submit();
    }
    fixture.detectChanges();
    http.expectNone('/api/auth/register');
    expect(el.textContent).toContain('254');
  });

  it('applies the password rules and refuses markup in the name before calling the server', () => {
    const { fixture, c, http, el } = setup();
    for (const password of ['Short1', 'alllettersonly', '123456789012', `a1${'x'.repeat(71)}`]) {
      c.form.setValue({ name: 'Asha', email: 'asha@example.com', password });
      c.submit();
    }
    fixture.detectChanges();
    expect(el.textContent).toContain('at least one letter and one number');
    c.form.setValue({ name: '<b>Win</b>', email: 'asha@example.com', password: 'StrongPass123' });
    c.submit();
    fixture.detectChanges();
    expect(el.textContent).toContain('without < or >');
    http.expectNone('/api/auth/register');
  });

  it('shows the server\'s refusal of a disposable or already-registered address under the email field', () => {
    const { fixture, c, http, el } = setup();
    c.form.setValue({ name: 'Asha', email: 'someone@mailinator.com', password: 'StrongPass123' });
    c.submit();
    http.expectOne('/api/auth/register').flush(
      { status: 400, code: 'VALIDATION_FAILED', message: 'x', fieldErrors: [{ field: 'email', message: "Please use a permanent email address. Disposable email services aren't accepted" }] },
      { status: 400, statusText: 'Bad Request' },
    );
    fixture.detectChanges();
    expect(el.textContent).toContain('permanent email address');
    expect(c.pending()).toBe(false);

    c.form.setValue({ name: 'Asha', email: 'taken@example.com', password: 'StrongPass123' });
    c.submit();
    http.expectOne('/api/auth/register').flush(
      { status: 409, code: 'CONFLICT', message: 'Email is already registered', fieldErrors: [{ field: 'email', message: 'Email is already registered' }] },
      { status: 409, statusText: 'Conflict' },
    );
    fixture.detectChanges();
    expect(el.textContent).toContain('Email is already registered');
  });
});
