import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { AuthState } from '../../core/services/auth-state.service';
import { LoginPageComponent } from './login-page.component';

const result = { id: 5, name: 'Asha Rao', email: 'asha@example.com', token: 'h.eyJyb2xlIjoiUk9MRV9VU0VSIn0.s' };

function setup(returnUrl: string | null = null) {
  localStorage.removeItem('ecommerce.guest-cart.v1');
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(withInterceptors([apiErrorInterceptor])),
      provideHttpClientTesting(),
      provideRouter([]),
      { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(returnUrl ? { returnUrl } : {}) } } },
    ],
  });
  const http = TestBed.inject(HttpTestingController);
  const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
  const fixture = TestBed.createComponent(LoginPageComponent);
  fixture.detectChanges();
  http.expectOne('/api/auth/config').flush({ googleEnabled: false, googleClientId: '' });
  return { fixture, c: fixture.componentInstance, http, navigate, el: fixture.nativeElement as HTMLElement };
}

describe('LoginPageComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('offers Google sign-in below the password form', () => {
    const { el } = setup();
    expect(el.querySelector('app-google-button')).not.toBeNull();
    const separator = el.querySelector('.or') as HTMLElement;
    expect(separator.textContent).toContain('or');
    expect(separator.compareDocumentPosition(el.querySelector('app-google-button')!) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });

  it('signs in with a password and goes back to where the user was headed', async () => {
    const { c, http, navigate } = setup('/orders');
    c.form.setValue({ email: 'asha@example.com', password: 'StrongPass123' });
    c.submit();
    http.expectOne('/api/auth/login').flush(result);
    await vi.waitFor(() => expect(navigate).toHaveBeenCalledWith('/orders'));
    expect(TestBed.inject(AuthState).user()?.email).toBe('asha@example.com');
  });

  it('treats a Google sign-in like a password one: same session, same destination, no open redirect', async () => {
    const { c, navigate } = setup('//evil.example');
    c.finish(result);
    await vi.waitFor(() => expect(navigate).toHaveBeenCalledWith('/'));
    expect(TestBed.inject(AuthState).isAuthenticated()).toBe(true);
    expect(c.pending()).toBe(false);
  });

  it('shows the server\'s message, such as the Google-only hint, when a password sign-in is refused', () => {
    const { c, http, el, fixture } = setup();
    c.form.setValue({ email: 'asha@gmail.com', password: 'whatever123' });
    c.submit();
    http.expectOne('/api/auth/login').flush(
      { status: 401, code: 'UNAUTHORIZED', message: 'This account was created with Google. Use Continue with Google, or set a password from your account settings.', fieldErrors: [] },
      { status: 401, statusText: 'Unauthorized' },
    );
    fixture.detectChanges();
    expect(c.pending()).toBe(false);
    expect(el.querySelector('.alert')?.textContent).toContain('Continue with Google');
  });
});
