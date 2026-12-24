import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { AuthState } from '../../core/services/auth-state.service';
import { ToastService } from '../../core/services/toast.service';
import { SignInFlow } from './sign-in-flow.service';

const guestCartKey = 'ecommerce.guest-cart.v1';
const result = {
  id: 5,
  name: 'Asha Rao',
  email: 'asha@example.com',
  token: 'header.eyJyb2xlIjoiUk9MRV9VU0VSIn0.signature',
};

describe('SignInFlow', () => {
  let http: HttpTestingController | null = null;
  function setup() {
    localStorage.removeItem(guestCartKey);
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])] });
    return {
      flow: TestBed.inject(SignInFlow),
      auth: TestBed.inject(AuthState),
      toast: TestBed.inject(ToastService),
      http: (http = TestBed.inject(HttpTestingController)),
      navigate: vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true),
    };
  }
  afterEach(() => {
    localStorage.removeItem(guestCartKey);
    http?.verify();
    http = null;
  });

  it('only follows same-site return paths', () => {
    expect(SignInFlow.safeTarget('/orders/5')).toBe('/orders/5');
    for (const hostile of ['https://evil.example', '//evil.example', '/\\evil.example', 'javascript:alert(1)', '', null, undefined]) {
      expect(SignInFlow.safeTarget(hostile as string | null)).toBe('/');
    }
  });

  it('stores the session, then goes to the return path', async () => {
    const { flow, auth, navigate } = setup();
    await flow.complete(result, '/checkout');
    expect(auth.user()?.email).toBe('asha@example.com');
    expect(auth.token()).toBe(result.token);
    expect(navigate).toHaveBeenCalledWith('/checkout');
  });

  it('merges a guest cart exactly like a password sign-in and reports items that could not be added', async () => {
    const { flow, http, toast, navigate } = setup();
    localStorage.setItem(guestCartKey, JSON.stringify([{ productId: 17, quantity: 1 }, { productId: 23, quantity: 2 }]));
    const done = flow.complete(result, null);
    http.expectOne('/api/cart/items').flush({});
    http.expectOne('/api/cart/items').flush({}, { status: 409, statusText: 'Conflict' });
    // the header badge re-reads the merged cart
    http.expectOne('/api/cart').flush({ items: [], totalQuantity: 1, totalAmount: 0 });
    await done;
    expect(toast.message()).toContain('One saved item could not be added');
    expect(navigate).toHaveBeenCalledWith('/');
    expect(localStorage.getItem(guestCartKey)).toBeNull();
  });

  it('still signs the user in when the cart cannot be synced at all', async () => {
    const { flow, auth, toast, navigate } = setup();
    vi.spyOn(Object.getPrototypeOf(flow['cart']), 'mergeGuestCart').mockReturnValue(
      new (await import('rxjs')).Observable((subscriber) => subscriber.error(new Error('down'))),
    );
    await flow.complete(result, '/orders');
    expect(auth.isAuthenticated()).toBe(true);
    expect(toast.message()).toContain('could not be synced');
    expect(navigate).toHaveBeenCalledWith('/orders');
  });
});
