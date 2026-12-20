import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import localeEnIn from '@angular/common/locales/en-IN';
import { LOCALE_ID } from '@angular/core';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { AdminOrdersPageComponent, parseOrderQuery } from './admin-orders-page.component';
import { orderPage, orderSummary } from './testing/admin-fixtures';

registerLocaleData(localeEnIn);

function setup(initial: Record<string, string> = {}) {
  const params = new BehaviorSubject(convertToParamMap(initial));
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter([]),
      { provide: LOCALE_ID, useValue: 'en-IN' },
      { provide: ActivatedRoute, useValue: { queryParamMap: params } },
    ],
  });
  const http = TestBed.inject(HttpTestingController);
  const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  const fixture = TestBed.createComponent(AdminOrdersPageComponent);
  fixture.detectChanges();
  const respond = (url: string, body: object) => {
    http.expectOne((request) => request.urlWithParams === url).flush(body);
    fixture.detectChanges();
  };
  return { fixture, component: fixture.componentInstance, el: fixture.nativeElement as HTMLElement, http, navigate, params, respond };
}

describe('parseOrderQuery', () => {
  it('keeps valid filters and drops unrecognised ones', () => {
    expect(
      parseOrderQuery(
        convertToParamMap({
          status: 'SHIPPED',
          paymentMethod: 'UPI',
          paymentStatus: 'SUCCEEDED',
          from: '2026-01-01',
          to: '2026-01-31',
          q: ' asha ',
          sort: 'total_desc',
          page: '2',
        }),
      ),
    ).toEqual({
      status: 'SHIPPED',
      paymentMethod: 'UPI',
      paymentStatus: 'SUCCEEDED',
      from: '2026-01-01',
      to: '2026-01-31',
      q: 'asha',
      sort: 'total_desc',
      page: 2,
    });
    const bad = parseOrderQuery(
      convertToParamMap({ status: 'NOPE', paymentMethod: 'BITCOIN', paymentStatus: 'x', from: 'yesterday', sort: 'random', page: '-3' }),
    );
    expect(bad).toMatchObject({ page: 0 });
    expect([bad.status, bad.paymentMethod, bad.paymentStatus, bad.from, bad.sort]).toEqual([
      undefined,
      undefined,
      undefined,
      undefined,
      undefined,
    ]);
  });
});

describe('AdminOrdersPageComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('loads the filters from the URL and renders each order with its badges, IST date and ₹ total', () => {
    const { component, el, respond } = setup({ status: 'CONFIRMED', paymentMethod: 'UPI', q: 'asha' });
    respond('/api/admin/orders?status=CONFIRMED&paymentMethod=UPI&q=asha&page=0&size=20', orderPage());

    expect(component.search.value).toBe('asha');
    const row = el.querySelector('tbody tr') as HTMLElement;
    expect(row.textContent).toContain('RF-000012');
    expect(row.textContent).toContain('11 Jan 2026, 12:10 am'); // 18:40Z shown in Asia/Kolkata
    expect(row.textContent).toContain('Asha Rao');
    expect(row.textContent).toContain('asha@example.com');
    expect(row.textContent).toContain('1,25,998.00'); // en-IN grouping
    expect(row.textContent).toContain('Confirmed');
    expect(row.textContent).toContain('UPI');
    expect(row.textContent).toContain('Paid');
    expect(row.querySelector('a')?.getAttribute('href')).toBe('/admin/orders/12');
    expect(row.querySelector('app-copy-button')).not.toBeNull();
  });

  it('shows the six status tabs with counts and an "All" total', () => {
    const { el, respond } = setup();
    respond('/api/admin/orders?page=0&size=20', orderPage());
    const tabs = [...el.querySelectorAll('[role=tab]')].map((tab) => tab.textContent?.replace(/\s+/g, ' ').trim());
    expect(tabs).toEqual(['All 15', 'Pending 4', 'Confirmed 3', 'Packing 2', 'Shipped 1', 'Delivered 5', 'Cancelled 0']);
  });

  it('writes tab, filter, date, sort and page changes to the URL', () => {
    const { component, navigate, respond } = setup({ page: '2' });
    respond('/api/admin/orders?page=2&size=20', orderPage([orderSummary()], { page: 2, totalPages: 4 }));

    component.selectTab('SHIPPED');
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { page: null, status: 'SHIPPED' } }));

    component.filters.patchValue({ paymentMethod: 'NET_BANKING', paymentStatus: 'REFUNDED', from: '2026-01-01', to: '2026-01-31' });
    component.applyFilters();
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({
      queryParams: { page: null, paymentMethod: 'NET_BANKING', paymentStatus: 'REFUNDED', from: '2026-01-01', to: '2026-01-31' },
    }));

    component.toggleSort('total');
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { sort: 'total_desc' } }));
    component.toggleSort('created');
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { sort: 'created_asc' } }));

    component.go(3);
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { page: 3 } }));
  });

  it('refuses an inverted date range without touching the URL', () => {
    const { component, navigate, respond } = setup();
    respond('/api/admin/orders?page=0&size=20', orderPage());
    component.filters.patchValue({ from: '2026-02-10', to: '2026-02-01' });
    component.applyFilters();
    expect(component.dateError()).toContain('cannot be after');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('reflects the active sort for assistive tech', () => {
    const { component, el, respond } = setup({ sort: 'total_asc' });
    respond('/api/admin/orders?sort=total_asc&page=0&size=20', orderPage());
    expect(component.ariaSort('total')).toBe('ascending');
    expect(component.ariaSort('created')).toBe('none');
    expect(el.querySelector('th[aria-sort=ascending]')).not.toBeNull();
  });

  it('shows a skeleton while loading, an empty state with a clear action, and an error with retry', () => {
    const { fixture, component, el, http, navigate, params, respond } = setup({ q: 'zzz' });
    expect(el.querySelectorAll('tr.skeleton').length).toBeGreaterThan(0);
    respond('/api/admin/orders?q=zzz&page=0&size=20', orderPage([], { totalElements: 0 }));
    expect(el.textContent).toContain('No orders found');
    (el.querySelector('.empty button') as HTMLButtonElement).click();
    expect(navigate).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: expect.objectContaining({ q: null }) }));

    params.next(convertToParamMap({}));
    http
      .expectOne((r) => r.urlWithParams === '/api/admin/orders?page=0&size=20')
      .flush({ message: 'down' }, { status: 503, statusText: 'Unavailable' });
    fixture.detectChanges();
    expect(component.error()).not.toBe('');
    expect(el.querySelector('[role=alert]')).not.toBeNull();
    (el.querySelector('.empty button') as HTMLButtonElement).click();
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParamsHandling: 'merge' }));
  });

  it('labels an order without a payment record', () => {
    const { el, respond } = setup();
    respond('/api/admin/orders?page=0&size=20', orderPage([orderSummary({ paymentStatus: null, paymentMethod: 'UNKNOWN', customerName: null })]));
    expect(el.querySelector('tbody')?.textContent).toContain('No payment');
    expect(el.querySelector('tbody')?.textContent).toContain('Unknown');
    expect(el.querySelector('tbody td:nth-child(3) strong')?.textContent).toBe('asha@example.com');
  });
});
