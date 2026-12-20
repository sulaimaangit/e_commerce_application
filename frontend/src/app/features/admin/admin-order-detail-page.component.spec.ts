import { registerLocaleData } from '@angular/common';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import localeEnIn from '@angular/common/locales/en-IN';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { AdminOrderDetailPageComponent } from './admin-order-detail-page.component';
import { orderDetail } from './testing/admin-fixtures';

registerLocaleData(localeEnIn);

function setup() {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(withInterceptors([apiErrorInterceptor])),
      provideHttpClientTesting(),
      provideRouter([]),
      { provide: LOCALE_ID, useValue: 'en-IN' },
      { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => '12' } } } },
    ],
  });
  const http = TestBed.inject(HttpTestingController);
  const fixture = TestBed.createComponent(AdminOrderDetailPageComponent);
  fixture.detectChanges();
  const load = (detail = orderDetail()) => {
    http.expectOne('/api/admin/orders/12').flush(detail);
    fixture.detectChanges();
  };
  const text = () => (fixture.nativeElement as HTMLElement).textContent?.replace(/\s+/g, ' ') ?? '';
  const click = (label: string) => {
    const button = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')].find((b) =>
      b.textContent?.includes(label),
    );
    expect(button, `button "${label}"`).toBeTruthy();
    button!.click();
    fixture.detectChanges();
  };
  return { fixture, component: fixture.componentInstance, el: fixture.nativeElement as HTMLElement, http, load, text, click };
}

describe('AdminOrderDetailPageComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('shows a skeleton, then the customer, shipping, items, totals, payment and timeline', () => {
    const { el, load, text } = setup();
    expect(el.querySelector('[aria-busy=true]')).not.toBeNull();
    load();

    expect(text()).toContain('RF-000012');
    expect(text()).toContain('Placed 11 Jan 2026, 12:10 am IST');
    expect(text()).toContain('Asha Rao');
    expect(text()).toContain('asha@example.com');
    expect(text()).toContain('12 MG Road');
    expect(text()).toContain('Bengaluru, Karnataka 560038');
    // items: catalog fields when known, the stored name and a placeholder when not
    expect(text()).toContain('Ryzen 7 7800X3D');
    expect(text()).toContain('AMD');
    expect(text()).toContain('Processor (CPU)');
    expect(text()).toContain('Brand unavailable');
    expect(el.querySelectorAll('tbody img').length).toBe(1);
    expect(text()).toContain('₹34,999.00');
    expect(text()).toContain('₹17,998.00');
    // totals
    expect(text()).toMatch(/Subtotal\s*₹52,997\.00/);
    expect(text()).toMatch(/Grand total\s*₹52,997\.00/);
    // payment panel
    expect(text()).toContain('UPI');
    expect(text()).toContain('pi_test_900');
    expect(text()).toContain('Paid');
    expect(text()).toContain('11 Jan 2026, 12:15 am IST'); // paid_at is stored in UTC, shown in IST
    expect(text()).toMatch(/Refund\s*None/);
    // timeline with timestamps and actors
    expect(text()).toContain('Pending');
    expect(text()).toContain('by asha@example.com');
    expect(text()).toContain('Payment received');
    expect(el.querySelectorAll('.timeline li').length).toBe(2);
    // copy buttons for ids
    expect(el.querySelectorAll('app-copy-button').length).toBeGreaterThanOrEqual(4);
  });

  it('says so instead of failing when payment information is unavailable or no address exists', () => {
    const { load, text } = setup();
    load(
      orderDetail({
        shipping: null,
        payment: {
          available: false,
          message: 'Payment information unavailable',
          paymentId: null,
          method: 'UNKNOWN',
          provider: null,
          reference: null,
          status: null,
          paidAt: null,
          refundStatus: 'NONE',
          refundAmount: null,
          refundedAt: null,
        },
      }),
    );
    expect(text()).toContain('Payment information unavailable');
    expect(text()).toContain('No delivery address was recorded');
    expect(text()).toContain('Unknown');
  });

  it('shows refund details when the payment was refunded', () => {
    const { load, text } = setup();
    load(
      orderDetail({
        status: 'CANCELLED',
        allowedTransitions: [],
        canCancel: false,
        payment: { ...orderDetail().payment, status: 'REFUNDED', refundStatus: 'REFUNDED', refundAmount: 52997, refundedAt: '2026-01-12T05:00:00Z' },
      }),
    );
    expect(text()).toContain('Refunded');
    expect(text()).toContain('₹52,997.00 on 12 Jan 2026, 10:30 am IST');
  });

  it('offers only the allowed next status and asks for confirmation before changing it', () => {
    const { fixture, component, http, load, click, text } = setup();
    load();
    expect(text()).toContain('Mark as Packing');
    expect(text()).not.toContain('Mark as Shipped');

    click('Mark as Packing');
    expect(text()).toContain('Move this order to “Packing”?');
    http.expectNone('/api/admin/orders/12/status');

    click('Back');
    expect(component.pending()).toBeNull();

    click('Mark as Packing');
    click('Yes, confirm');
    const request = http.expectOne('/api/admin/orders/12/status');
    expect(request.request.method).toBe('PATCH');
    expect(request.request.body).toEqual({ status: 'PACKED' });
    request.flush({ id: 12, status: 'PACKED' });
    http.expectOne('/api/admin/orders/12').flush(orderDetail({ status: 'PACKED', allowedTransitions: ['SHIPPED'], canCancel: false }));
    fixture.detectChanges();
    expect(text()).toContain('Mark as Shipping'.replace('Shipping', 'Shipped'));
    expect(component.notice()).toBe('Order moved to Packing.');
  });

  it('cancels only after confirmation, and hides cancel when the order can no longer be cancelled', () => {
    const { fixture, component, http, load, click, text } = setup();
    load();
    click('Cancel order');
    expect(text()).toContain('a payment already taken is refunded');
    click('Yes, cancel order');
    const request = http.expectOne('/api/admin/orders/12/cancel');
    expect(request.request.method).toBe('POST');
    request.flush({ id: 12, status: 'CANCELLED' });
    http.expectOne('/api/admin/orders/12').flush(orderDetail({ status: 'CANCELLED', allowedTransitions: [], canCancel: false }));
    fixture.detectChanges();
    expect(component.notice()).toBe('Order cancelled.');
    expect(text()).not.toContain('Cancel order');
  });

  it('shows the server message when a change is rejected and reloads the order', () => {
    const { component, http, load, click } = setup();
    load();
    click('Mark as Packing');
    click('Yes, confirm');
    http
      .expectOne('/api/admin/orders/12/status')
      .flush({ status: 409, code: 'CONFLICT', message: 'Invalid order status transition: SHIPPED to PACKED', fieldErrors: [] }, { status: 409, statusText: 'Conflict' });
    http.expectOne('/api/admin/orders/12').flush(orderDetail({ status: 'SHIPPED', allowedTransitions: ['DELIVERED'] }));
    expect(component.actionError()).toContain('Invalid order status transition');
    expect(component.order()?.status).toBe('SHIPPED');
  });

  it('offers a retry when the order cannot be loaded', () => {
    const { component, el, fixture, http } = setup();
    http.expectOne('/api/admin/orders/12').flush({ message: 'Order not found' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    expect(component.error()).not.toBe('');
    (el.querySelector('.empty button') as HTMLButtonElement).click();
    http.expectOne('/api/admin/orders/12').flush(orderDetail());
    fixture.detectChanges();
    expect(component.order()?.orderNumber).toBe('RF-000012');
  });
});
