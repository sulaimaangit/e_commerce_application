import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { OrderConfirmationPageComponent } from './order-confirmation-page.component';

const order = (status: string, paymentMethod: string) => ({
  id: 46,
  status,
  totalAmount: 3200,
  paymentIntentId: null,
  paymentClientSecret: null,
  items: [{ productId: 7, productName: 'Ryzen 5', quantity: 2, unitPrice: 1600, lineTotal: 3200 }],
  createdAt: '2026-12-24T06:00:00Z',
  updatedAt: '2026-12-24T06:00:00Z',
  paymentMethod,
  paymentStatus: null,
});

async function setup() {
  vi.useFakeTimers();
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(withInterceptors([apiErrorInterceptor])),
      provideHttpClientTesting(),
      provideRouter([]),
      { provide: LOCALE_ID, useValue: 'en-IN' },
      { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: '46' }) } } },
    ],
  });
  const http = TestBed.inject(HttpTestingController);
  const fixture = TestBed.createComponent(OrderConfirmationPageComponent);
  fixture.detectChanges();
  const tick = async (ms: number) => {
    await vi.advanceTimersByTimeAsync(ms);
    fixture.detectChanges();
  };
  return { fixture, http, tick, text: () => (fixture.nativeElement as HTMLElement).textContent?.replace(/\s+/g, ' ') ?? '' };
}

describe('OrderConfirmationPageComponent', () => {
  afterEach(() => {
    TestBed.inject(HttpTestingController).verify();
    vi.useRealTimers();
  });

  it('follows a cash-on-delivery order from pending to confirmed and asks for the cash on arrival', async () => {
    const { http, tick, text } = await setup();
    await tick(0);
    http.expectOne('/api/orders/46').flush(order('PENDING', 'CASH_ON_DELIVERY'));
    await tick(0);
    expect(text()).toContain('pay when your order arrives');

    await tick(2_000);
    http.expectOne('/api/orders/46').flush(order('CONFIRMED', 'CASH_ON_DELIVERY'));
    await tick(0);
    expect(text()).toContain('Your order is confirmed');
    expect(text()).toContain('₹3,200.00 ready to pay when it arrives');

    // a final status stops the polling
    await tick(60_000);
    http.expectNone('/api/orders/46');
  });

  it('does not mention cash for an order paid online', async () => {
    const { http, tick, text } = await setup();
    await tick(0);
    http.expectOne('/api/orders/46').flush(order('CONFIRMED', 'UPI'));
    await tick(0);
    expect(text()).toContain('Your order is confirmed');
    expect(text()).not.toContain('ready to pay');
  });
});
