import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { Order } from '../../core/models/api.models';
import { ORDER_REFRESH_MS, OrderDetailPageComponent, buildSteps } from './order-detail-page.component';

const order = (over: Partial<Order> = {}): Order => ({
  id: 42,
  status: 'PENDING',
  totalAmount: 1000,
  paymentIntentId: null,
  paymentClientSecret: null,
  items: [{ productId: 1, productName: 'i5 10400', quantity: 1, unitPrice: 1000, lineTotal: 1000 }],
  createdAt: '2026-12-20T10:00:00Z',
  updatedAt: '2026-12-20T10:00:00Z',
  paymentMethod: 'CARD',
  paymentStatus: null,
  timeline: [{ status: 'PENDING', at: '2026-12-20T10:00:00Z', note: 'Order placed' }],
  ...over,
});

describe('buildSteps', () => {
  it('marks reached steps done, the current one current and the rest upcoming', () => {
    const steps = buildSteps(
      order({
        status: 'PACKED',
        timeline: [
          { status: 'PENDING', at: '2026-12-20T10:00:00Z', note: 'Order placed' },
          { status: 'CONFIRMED', at: '2026-12-20T10:01:00Z', note: 'Payment received' },
          { status: 'PACKED', at: '2026-12-21T09:00:00Z', note: null },
        ],
      }),
    );
    expect(steps.map((s) => `${s.status}:${s.state}`)).toEqual([
      'PENDING:done',
      'CONFIRMED:done',
      'PACKED:current',
      'SHIPPED:upcoming',
      'DELIVERED:upcoming',
    ]);
    expect(steps[1].at).toBe('2026-12-20T10:01:00Z');
    expect(steps[3].at).toBeNull();
  });

  it('ends a cancelled order at the cancellation, after the steps it reached', () => {
    const steps = buildSteps(
      order({
        status: 'CANCELLED',
        timeline: [
          { status: 'PENDING', at: '2026-12-20T10:00:00Z', note: 'Order placed' },
          { status: 'CANCELLED', at: '2026-12-20T10:05:00Z', note: 'Payment failed' },
        ],
      }),
    );
    expect(steps.map((s) => `${s.status}:${s.state}`)).toEqual(['PENDING:done', 'CANCELLED:cancelled']);
    expect(steps[1].note).toBe('Payment failed');
  });

  it('still shows when an order without recorded history was placed', () => {
    const steps = buildSteps(order({ timeline: undefined }));
    expect(steps[0]).toEqual(expect.objectContaining({ state: 'current', at: '2026-12-20T10:00:00Z' }));
  });
});

describe('OrderDetailPageComponent', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    TestBed.inject(HttpTestingController).verify();
    vi.useRealTimers();
  });

  function setup() {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: LOCALE_ID, useValue: 'en-IN' },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: '42' }) } } },
      ],
    });
    const fixture = TestBed.createComponent(OrderDetailPageComponent);
    fixture.detectChanges();
    return { fixture, http: TestBed.inject(HttpTestingController), el: fixture.nativeElement as HTMLElement };
  }

  it('shows a friendly status and the timeline, then refreshes while the order is moving', () => {
    const { fixture, http, el } = setup();
    http.expectOne('/api/orders/42').flush(order());
    fixture.detectChanges();
    expect(el.querySelector('h1')?.textContent).toContain('Order placed');
    expect(el.querySelectorAll('.timeline li')).toHaveLength(5);
    expect(el.textContent).toContain('Updates automatically');

    vi.advanceTimersByTime(ORDER_REFRESH_MS);
    http.expectOne('/api/orders/42').flush(
      order({
        status: 'CONFIRMED',
        timeline: [
          { status: 'PENDING', at: '2026-12-20T10:00:00Z', note: 'Order placed' },
          { status: 'CONFIRMED', at: '2026-12-20T10:01:00Z', note: 'Payment received' },
        ],
      }),
    );
    fixture.detectChanges();
    expect(el.querySelector('h1')?.textContent).toContain('Confirmed');
    expect(el.querySelector('.timeline li[aria-current="step"]')?.textContent).toContain('Confirmed');
  });

  it('stops refreshing once the order is delivered', () => {
    const { fixture, http, el } = setup();
    http.expectOne('/api/orders/42').flush(order({ status: 'DELIVERED' }));
    fixture.detectChanges();
    expect(el.textContent).not.toContain('Updates automatically');
    vi.advanceTimersByTime(ORDER_REFRESH_MS * 3);
    http.expectNone('/api/orders/42');
  });

  it('keeps what is on screen when a refresh fails', () => {
    const { fixture, http, el } = setup();
    http.expectOne('/api/orders/42').flush(order());
    vi.advanceTimersByTime(ORDER_REFRESH_MS);
    http.expectOne('/api/orders/42').flush(null, { status: 503, statusText: 'Unavailable' });
    fixture.detectChanges();
    expect(el.querySelector('h1')?.textContent).toContain('Order placed');
    expect(el.querySelector('[role=alert]')).toBeNull();
  });
});
