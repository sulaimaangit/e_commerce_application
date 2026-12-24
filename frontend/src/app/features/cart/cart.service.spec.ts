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
    let name = '';
    service.add(17, 2).subscribe((cart) => (name = cart.items[0].productName));

    // only the name is looked up, from the public product API
    http.expectOne('/api/products/17').flush({ id: 17, name: 'Ryzen 7 7700X' });
    expect(name).toBe('Ryzen 7 7700X');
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
    http.match(() => true).forEach((request) => request.flush({}));
  });

  it('changes and removes guest lines locally', () => {
    service.add(17, 2).subscribe();
    service.add(23, 1).subscribe();
    service.setQuantity(17, 5).subscribe();
    expect(JSON.parse(localStorage.getItem(guestCartKey) ?? 'null')).toEqual([
      { productId: 17, quantity: 5 },
      { productId: 23, quantity: 1 },
    ]);
    expect(service.count()).toBe(6);
    service.remove(17).subscribe();
    expect(JSON.parse(localStorage.getItem(guestCartKey) ?? 'null')).toEqual([{ productId: 23, quantity: 1 }]);
    expect(service.count()).toBe(1);
    http.expectNone('/api/cart/items/17');
    // a product that no longer loads keeps its placeholder name instead of breaking the cart
    http.match('/api/products/23').forEach((request) => request.flush({}, { status: 404, statusText: 'Not Found' }));
    http.match('/api/products/17').forEach((request) => request.flush({ id: 17, name: 'CPU' }));
  });

  it('sends quantity changes and removals for a signed-in cart', () => {
    TestBed.inject(AuthState).setSession({
      id: 1,
      name: 'Buyer',
      email: 'buyer@example.com',
      token: 'header.eyJyb2xlIjoiUk9MRV9VU0VSIn0.signature',
    });
    service.setQuantity(17, 4).subscribe();
    const put = http.expectOne('/api/cart/items/17');
    expect(put.request.method).toBe('PUT');
    expect(put.request.body).toEqual({ quantity: 4 });
    put.flush({ items: [], totalQuantity: 4, totalAmount: 0 });
    expect(service.count()).toBe(4);

    service.remove(17).subscribe();
    const del = http.expectOne('/api/cart/items/17');
    expect(del.request.method).toBe('DELETE');
    del.flush({ items: [], totalQuantity: 0, totalAmount: 0 });
    expect(service.count()).toBe(0);
  });
});
