import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { AuthState } from '../../core/services/auth-state.service';
import { CartPageComponent } from './cart-page.component';

const line = (productId: number, quantity: number, unitPrice = 1000) => ({
  productId,
  productName: `Part ${productId}`,
  quantity,
  unitPrice,
  lineTotal: unitPrice * quantity,
});
const cart = (...items: ReturnType<typeof line>[]) => ({
  items,
  totalQuantity: items.reduce((n, i) => n + i.quantity, 0),
  totalAmount: items.reduce((n, i) => n + i.lineTotal, 0),
});

function setup() {
  TestBed.configureTestingModule({
    providers: [provideHttpClient(withInterceptors([apiErrorInterceptor])), provideHttpClientTesting(), provideRouter([])],
  });
  TestBed.inject(AuthState).setSession({
    id: 1,
    name: 'Buyer',
    email: 'buyer@example.com',
    token: 'header.eyJyb2xlIjoiUk9MRV9VU0VSIn0.signature',
  });
  const http = TestBed.inject(HttpTestingController);
  const fixture = TestBed.createComponent(CartPageComponent);
  fixture.detectChanges();
  http.expectOne('/api/cart').flush(cart(line(7, 2), line(9, 1)));
  fixture.detectChanges();
  const el: HTMLElement = fixture.nativeElement;
  const click = (label: string) => {
    (el.querySelector(`button[aria-label="${label}"]`) as HTMLButtonElement).click();
    fixture.detectChanges();
  };
  return { fixture, http, el, click };
}

describe('CartPageComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('steps a line up and down and removes it', () => {
    const { fixture, http, el, click } = setup();
    expect(el.querySelectorAll('.qty')[0].textContent?.trim()).toBe('2');

    click('One more Part 7');
    const up = http.expectOne('/api/cart/items/7');
    expect(up.request.method).toBe('PUT');
    expect(up.request.body).toEqual({ quantity: 3 });
    up.flush(cart(line(7, 3), line(9, 1)));
    fixture.detectChanges();
    expect(el.querySelectorAll('.qty')[0].textContent?.trim()).toBe('3');

    // at quantity 1 the minus button removes the line
    click('Remove Part 9');
    const minus = http.expectOne('/api/cart/items/9');
    expect(minus.request.method).toBe('DELETE');
    minus.flush(cart(line(7, 3)));
    fixture.detectChanges();
    expect(el.querySelectorAll('.row').length).toBe(1);

    click('Remove Part 7 from the cart');
    http.expectOne('/api/cart/items/7').flush(cart());
    fixture.detectChanges();
    expect(el.textContent).toContain('Your cart is empty');
  });

  it('keeps the cart on screen when a change fails', () => {
    const { fixture, http, el, click } = setup();
    click('One more Part 7');
    http
      .expectOne('/api/cart/items/7')
      .flush({ message: 'Only 2 left in stock' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain('Only 2 left in stock');
    expect(el.querySelectorAll('.row').length).toBe(2);
  });
});
