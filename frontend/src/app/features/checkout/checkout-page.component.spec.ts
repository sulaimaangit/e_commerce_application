import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { AuthState } from '../../core/services/auth-state.service';
import { ToastService } from '../../core/services/toast.service';
import { unverifiedToken, verifiedToken } from '../../core/testing/tokens';
import { SavedAddress } from '../user/user.models';
import { CheckoutPageComponent } from './checkout-page.component';

const cart = {
  items: [{ productId: 7, productName: 'Vengeance 32GB', quantity: 2, unitPrice: 8999, lineTotal: 17998 }],
  totalQuantity: 2,
  totalAmount: 17998,
};
const states = ['Delhi', 'Karnataka', 'Maharashtra'];
const saved = (id: number, label: string, isDefault: boolean): SavedAddress => ({
  id,
  label,
  recipientName: 'Asha Rao',
  phone: '+919876543210',
  line1: `${id} MG Road`,
  line2: 'Indiranagar',
  landmark: 'Near the metro',
  city: 'Bengaluru',
  state: 'Karnataka',
  pincode: '560038',
  isDefault,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
});

function setup(addresses: SavedAddress[] | 'fail' = [], token = 'header.eyJyb2xlIjoiUk9MRV9VU0VSIn0.signature') {
  TestBed.configureTestingModule({ providers: [provideHttpClient(withInterceptors([apiErrorInterceptor])), provideHttpClientTesting(), provideRouter([])] });
  TestBed.inject(AuthState).setSession({
    id: 1,
    name: 'Asha Rao',
    email: 'asha@example.com',
    token,
  });
  const http = TestBed.inject(HttpTestingController);
  const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  const fixture = TestBed.createComponent(CheckoutPageComponent);
  fixture.detectChanges();
  http.expectOne('/api/cart').flush(cart);
  const request = http.expectOne('/api/users/me/addresses');
  if (addresses === 'fail') request.flush({ message: 'down' }, { status: 503, statusText: 'Unavailable' });
  else request.flush(addresses);
  http.expectOne('/api/users/states').flush(states);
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
  return { fixture, c: fixture.componentInstance, http, navigate, fill, el: fixture.nativeElement as HTMLElement };
}

describe('CheckoutPageComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('offers the four payment methods with card selected', () => {
    const { fixture, c } = setup();
    expect(c.paymentChoices.map((p) => p.value)).toEqual(['CARD', 'UPI', 'NET_BANKING', 'CASH_ON_DELIVERY']);
    expect(c.form.controls.paymentMethod.value).toBe('CARD');
    expect(fixture.nativeElement.querySelectorAll('input[type=radio]:not([name=address-choice])').length).toBe(4);
  });

  it('shows the new-address form with a state dropdown when the buyer has no saved addresses', () => {
    const { c, el } = setup([]);
    expect(c.choice()).toBe('new');
    expect(el.querySelector('#co-name')).not.toBeNull();
    expect([...el.querySelectorAll('#co-state option')].map((o) => o.textContent?.trim())).toEqual(['Select a state', ...states]);
    expect(el.querySelector('input[name=address-choice]')).toBeNull(); // nothing saved, so nothing to choose between
  });

  it('lists saved addresses with the default preselected and hides the form until "new" is chosen', () => {
    const { fixture, c, el } = setup([saved(1, 'Office', false), saved(2, 'Home', true)]);
    expect(c.choice()).toBe(2);
    const radios = [...el.querySelectorAll<HTMLInputElement>('input[name=address-choice]')];
    expect(radios.map((r) => r.checked)).toEqual([false, true, false]);
    expect(el.textContent).toContain('Default');
    expect(el.querySelector('#co-name')).toBeNull();

    radios[2].click();
    radios[2].dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(c.choice()).toBe('new');
    expect(el.querySelector('#co-name')).not.toBeNull();
  });

  it('places the order with the chosen saved address as a snapshot and never calls anything else', () => {
    const { c, http, navigate } = setup([saved(1, 'Office', false), saved(2, 'Home', true)]);
    c.choice.set(1);
    c.form.patchValue({ paymentMethod: 'UPI' });
    c.placeOrder();

    const request = http.expectOne('/api/orders');
    expect(request.request.body).toEqual({
      items: [{ productId: 7, quantity: 2 }],
      paymentMethod: 'UPI',
      shippingAddress: {
        recipientName: 'Asha Rao',
        phone: '+919876543210',
        line1: '1 MG Road',
        line2: 'Indiranagar, Near the metro',
        city: 'Bengaluru',
        state: 'Karnataka',
        postalCode: '560038',
        country: 'IN',
      },
    });
    request.flush({ id: 31, status: 'PENDING' });
    expect(navigate).toHaveBeenCalledWith(['/checkout/confirmation', 31]);
  });

  it('will not place the order until a new address is valid', () => {
    const { c, http, fill } = setup();
    c.placeOrder();
    http.expectNone('/api/orders');
    expect(c.form.controls.line1.invalid).toBe(true);

    fill();
    c.form.patchValue({ postalCode: '012345' }); // PIN codes cannot start with 0
    c.placeOrder();
    http.expectNone('/api/orders');
    expect(c.form.controls.postalCode.invalid).toBe(true);
  });

  it('sends a typed address with the order and does not save it unless asked', () => {
    const { c, http, navigate, fill } = setup();
    fill();
    c.form.patchValue({ paymentMethod: 'NET_BANKING' });
    c.placeOrder();

    const request = http.expectOne('/api/orders');
    expect(request.request.body.shippingAddress).toEqual({
      recipientName: 'Asha Rao',
      phone: '+91 98765 43210',
      line1: '12 MG Road',
      line2: 'Indiranagar',
      city: 'Bengaluru',
      state: 'Karnataka',
      postalCode: '560038',
      country: 'IN',
    });
    expect(request.request.body.paymentMethod).toBe('NET_BANKING');
    expect(request.request.headers.get('Idempotency-Key')).toBeTruthy();
    http.expectNone('/api/users/me/addresses');
    request.flush({ id: 32, status: 'PENDING' });
    expect(navigate).toHaveBeenCalledWith(['/checkout/confirmation', 32]);
  });

  it('saves a new address first when asked, with the chosen label and as the default when it is the first', () => {
    const { c, http, fill } = setup([]);
    fill();
    c.form.patchValue({ saveAddress: true, label: 'Work' });
    c.placeOrder();

    const save = http.expectOne('/api/users/me/addresses');
    expect(save.request.method).toBe('POST');
    expect(save.request.body).toMatchObject({ label: 'Work', pincode: '560038', state: 'Karnataka', isDefault: true, landmark: null });
    save.flush(saved(9, 'Work', true));
    http.expectOne('/api/orders').flush({ id: 33, status: 'PENDING' });
  });

  it('still places the order if saving the address fails', () => {
    const { c, http, fill } = setup([]);
    fill();
    c.form.patchValue({ saveAddress: true });
    c.placeOrder();
    http.expectOne('/api/users/me/addresses').flush({ message: 'nope' }, { status: 409, statusText: 'Conflict' });
    http.expectOne('/api/orders').flush({ id: 34, status: 'PENDING' });
    expect(TestBed.inject(ToastService).message()).toContain('could not be saved');
  });

  it('falls back to typing the address when saved addresses cannot be loaded', () => {
    const { c, el } = setup('fail');
    expect(c.choice()).toBe('new');
    expect(el.querySelector('#co-name')).not.toBeNull();
  });

  it('keeps the order flow working and shows the server\'s message when ordering fails', () => {
    const { c, http, fill } = setup();
    fill();
    c.placeOrder();
    http.expectOne('/api/orders').flush({ message: 'Out of stock' }, { status: 409, statusText: 'Conflict' });
    expect(c.pending()).toBe(false);
    expect(c.error()).not.toBe('');
  });

  describe('email verification', () => {
    const button = (el: HTMLElement, text: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(text))!;

    it('explains why ordering is blocked, disables the button and never calls the server', () => {
      const { fixture, c, http, el, fill } = setup([], unverifiedToken);
      fixture.detectChanges();
      expect(c.unverified()).toBe(true);
      expect(el.querySelector('.verify-notice')?.textContent).toContain('Verify your email to place this order');
      expect(el.querySelector('.verify-notice')?.textContent).toContain('asha@example.com');
      expect((button(el, 'Place order') as HTMLButtonElement).disabled).toBe(true);
      fill();
      c.placeOrder();
      http.expectNone('/api/orders');
    });

    it('offers a resend with a cooldown right on the checkout page', () => {
      const { fixture, http, el } = setup([], unverifiedToken);
      button(el, 'Resend email').click();
      http.expectOne('/api/auth/resend-verification').flush({ alreadyVerified: false, cooldownSeconds: 60 });
      fixture.detectChanges();
      expect((button(el, 'Resend in 60s') as HTMLButtonElement).disabled).toBe(true);
    });

    it('shows no notice and allows ordering for a verified user', () => {
      const { c, el } = setup([], verifiedToken);
      expect(c.unverified()).toBe(false);
      expect(el.querySelector('.verify-notice')).toBeNull();
    });

    it('"I\'ve verified it" refreshes the session and unlocks the button', () => {
      const { fixture, http, el } = setup([], unverifiedToken);
      button(el, "I've verified it").click();
      http.expectOne('/api/auth/refresh').flush({ id: 1, name: 'Asha', email: 'asha@example.com', token: verifiedToken });
      fixture.detectChanges();
      expect(el.querySelector('.verify-notice')).toBeNull();
      expect((button(el, 'Place order') as HTMLButtonElement).disabled).toBe(false);
    });

    it('if the server still says EMAIL_NOT_VERIFIED (verified in another tab), refreshes once and retries', () => {
      const { c, http, navigate, fill } = setup([], verifiedToken); // this tab thinks it is verified
      fill();
      c.placeOrder();
      http.expectOne('/api/orders').flush(
        { status: 403, code: 'EMAIL_NOT_VERIFIED', message: 'Verify your email address to place orders.', fieldErrors: [] },
        { status: 403, statusText: 'Forbidden' },
      );
      // the refreshed token now really says verified, so the order is sent again, once
      http.expectOne('/api/auth/refresh').flush({ id: 1, name: 'Asha', email: 'asha@example.com', token: verifiedToken });
      http.expectOne('/api/orders').flush({ id: 40, status: 'PENDING' });
      expect(navigate).toHaveBeenCalledWith(['/checkout/confirmation', 40]);
    });

    it('if it is still unverified after the refresh, it stops and shows the notice instead of looping', () => {
      const { fixture, c, http, el, fill } = setup([], verifiedToken);
      fill();
      c.placeOrder();
      http.expectOne('/api/orders').flush(
        { status: 403, code: 'EMAIL_NOT_VERIFIED', message: 'Verify your email address to place orders.', fieldErrors: [] },
        { status: 403, statusText: 'Forbidden' },
      );
      http.expectOne('/api/auth/refresh').flush({ id: 1, name: 'Asha', email: 'asha@example.com', token: unverifiedToken });
      fixture.detectChanges();
      http.expectNone('/api/orders');
      expect(c.pending()).toBe(false);
      expect(el.querySelector('.verify-notice')).not.toBeNull();
    });
  });
});
