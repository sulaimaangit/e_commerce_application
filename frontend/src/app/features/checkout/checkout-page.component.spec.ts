import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { AuthState } from '../../core/services/auth-state.service';
import { CheckoutPageComponent } from './checkout-page.component';

const cart = {
  items: [{ productId: 7, productName: 'Vengeance 32GB', quantity: 2, unitPrice: 8999, lineTotal: 17998 }],
  totalQuantity: 2,
  totalAmount: 17998,
};

function setup() {
  TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])] });
  TestBed.inject(AuthState).setSession({
    id: 1,
    name: 'Asha Rao',
    email: 'asha@example.com',
    token: 'header.eyJyb2xlIjoiUk9MRV9VU0VSIn0.signature',
  });
  const http = TestBed.inject(HttpTestingController);
  const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  const fixture = TestBed.createComponent(CheckoutPageComponent);
  fixture.detectChanges();
  http.expectOne('/api/cart').flush(cart);
  fixture.detectChanges();
  const fill = () =>
    fixture.componentInstance.form.patchValue({
      recipientName: 'Asha Rao',
      phone: '+91 98765 43210',
      line1: '12 MG Road',
      line2: ' Indiranagar ',
      city: 'Bengaluru',
      state: 'Karnataka',
      postalCode: '560038',
    });
  return { fixture, c: fixture.componentInstance, http, navigate, fill };
}

describe('CheckoutPageComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('offers the four payment methods with card selected', () => {
    const { fixture, c } = setup();
    expect(c.paymentChoices.map((p) => p.value)).toEqual(['CARD', 'UPI', 'NET_BANKING', 'CASH_ON_DELIVERY']);
    expect(c.form.controls.paymentMethod.value).toBe('CARD');
    expect(fixture.nativeElement.querySelectorAll('input[type=radio]').length).toBe(4);
  });

  it('will not place the order until the delivery address is valid', () => {
    const { c, http, fill } = setup();
    c.placeOrder();
    http.expectNone('/api/orders');
    expect(c.form.controls.line1.invalid).toBe(true);

    fill();
    c.form.patchValue({ postalCode: '12345' }); // PIN codes have six digits
    c.placeOrder();
    http.expectNone('/api/orders');
    expect(c.form.controls.postalCode.invalid).toBe(true);
  });

  it('sends the payment method and shipping address with the items', () => {
    const { c, http, navigate, fill } = setup();
    fill();
    c.form.patchValue({ paymentMethod: 'UPI' });
    c.placeOrder();

    const request = http.expectOne('/api/orders');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      items: [{ productId: 7, quantity: 2 }],
      paymentMethod: 'UPI',
      shippingAddress: {
        recipientName: 'Asha Rao',
        phone: '+91 98765 43210',
        line1: '12 MG Road',
        line2: 'Indiranagar',
        city: 'Bengaluru',
        state: 'Karnataka',
        postalCode: '560038',
        country: 'IN',
      },
    });
    expect(request.request.headers.get('Idempotency-Key')).toBeTruthy();
    request.flush({ id: 31, status: 'PENDING' });
    expect(navigate).toHaveBeenCalledWith(['/checkout/confirmation', 31]);
  });

  it('omits an empty second address line and shows server-side errors', () => {
    const { c, http, fill } = setup();
    fill();
    c.form.patchValue({ line2: '' });
    c.placeOrder();
    const request = http.expectOne('/api/orders');
    expect(request.request.body.shippingAddress.line2).toBeUndefined();
    request.flush({ message: 'Out of stock' }, { status: 409, statusText: 'Conflict' });
    expect(c.pending()).toBe(false);
    expect(c.error()).not.toBe('');
  });
});
