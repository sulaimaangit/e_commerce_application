import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AuthState } from '../../core/services/auth-state.service';
import { CartService } from './cart.service';

const guestCartKey = 'ecommerce.guest-cart.v1';

describe('CartService guest cart', () => {
  let service: CartService;
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.removeItem(guestCartKey);
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(CartService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.removeItem(guestCartKey);
  });

  it('stores only product ids and quantities before authentication', () => {
    service.add(17, 2).subscribe();

    expect(JSON.parse(localStorage.getItem(guestCartKey) ?? 'null')).toEqual([
      { productId: 17, quantity: 2 },
    ]);
    http.expectNone('/api/cart/items');
  });

  it('attempts every guest item and clears the local copy after per-item failures', () => {
    localStorage.setItem(
      guestCartKey,
      JSON.stringify([
        { productId: 17, quantity: 1 },
        { productId: 23, quantity: 2 },
      ]),
    );
    TestBed.inject(AuthState).setSession({
      id: 1,
      name: 'Buyer',
      email: 'buyer@example.com',
      token: 'header.eyJyb2xlIjoiUk9MRV9VU0VSIn0.signature',
    });

    let failedCount = -1;
    service.mergeGuestCart().subscribe((count) => (failedCount = count));
    http.expectOne('/api/cart/items').flush({});
    http.expectOne('/api/cart/items').flush({}, { status: 409, statusText: 'Conflict' });
    // the header badge re-reads the merged cart
    http.expectOne('/api/cart').flush({ items: [], totalQuantity: 1, totalAmount: 0 });

    expect(failedCount).toBe(1);
    expect(localStorage.getItem(guestCartKey)).toBeNull();
    expect(service.count()).toBe(1);
  });

  it('keeps a live count for the header badge', () => {
    service.add(17, 2).subscribe();
    service.add(23, 1).subscribe();
    expect(service.count()).toBe(3);
    service.clear().subscribe();
    expect(service.count()).toBe(0);
  });
});
