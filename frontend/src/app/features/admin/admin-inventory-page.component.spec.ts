import { registerLocaleData } from '@angular/common';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import localeEnIn from '@angular/common/locales/en-IN';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { AdminInventoryPageComponent, parseInventoryQuery } from './admin-inventory-page.component';
import { inventoryPage, stockRow } from './testing/admin-fixtures';

registerLocaleData(localeEnIn);

const brands = [
  { id: 1, name: 'Corsair', slug: 'corsair', active: true },
  { id: 2, name: 'Kingston', slug: 'kingston', active: true },
];
const sub = (id: number, name: string) => ({ id, categoryId: 10, name, slug: name, displayOrder: id, active: true });
const categories = [
  { id: 10, name: 'RAM', slug: 'ram', description: null, displayOrder: 10, active: true, subcategories: [sub(100, 'Desktop DDR5'), sub(101, 'Desktop DDR4')] },
  { id: 20, name: 'Mouse', slug: 'mouse', description: null, displayOrder: 20, active: true, subcategories: [] },
];

function setup(initial: Record<string, string> = {}) {
  const params = new BehaviorSubject(convertToParamMap(initial));
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(withInterceptors([apiErrorInterceptor])),
      provideHttpClientTesting(),
      provideRouter([]),
      { provide: LOCALE_ID, useValue: 'en-IN' },
      { provide: ActivatedRoute, useValue: { queryParamMap: params } },
    ],
  });
  const http = TestBed.inject(HttpTestingController);
  const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  const fixture = TestBed.createComponent(AdminInventoryPageComponent);
  fixture.detectChanges();
  http.expectOne('/api/brands?includeInactive=true').flush(brands);
  http.expectOne('/api/categories?includeInactive=true').flush(categories);
  const respond = (url: string, body: object) => {
    http.expectOne((r) => r.urlWithParams === url).flush(body);
    fixture.detectChanges();
  };
  const el = fixture.nativeElement as HTMLElement;
  return { fixture, c: fixture.componentInstance, el, http, navigate, params, respond };
}

describe('parseInventoryQuery', () => {
  it('keeps valid values and drops malformed ones', () => {
    expect(parseInventoryQuery(convertToParamMap({ q: ' ram ', brandId: '2', categoryId: '10', subcategoryId: '100', status: 'LOW_STOCK', sort: 'available_asc', page: '3' })))
      .toEqual({ q: 'ram', brandId: 2, categoryId: 10, subcategoryId: 100, status: 'LOW_STOCK', sort: 'available_asc', page: 3 });
    const bad = parseInventoryQuery(convertToParamMap({ brandId: 'x', categoryId: '-1', status: 'MAYBE', sort: 'random', page: 'z' }));
    expect(bad).toMatchObject({ page: 0 });
    expect([bad.brandId, bad.categoryId, bad.status, bad.sort]).toEqual([undefined, undefined, undefined, undefined]);
  });
});

describe('AdminInventoryPageComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('shows summary cards and one row per product with SKU, quantities, badge and IST update time', () => {
    const { el, respond } = setup({ q: 'veng', status: 'LOW_STOCK' });
    respond(
      '/api/admin/inventory?q=veng&status=LOW_STOCK&page=0&size=20',
      inventoryPage([stockRow({ status: 'LOW_STOCK', available: 2, onHand: 5, reserved: 3 })]),
    );

    expect([...el.querySelectorAll('.card strong')].map((n) => n.textContent)).toEqual(['120', '9', '4']);
    expect(el.querySelector('.card.warn')?.classList.contains('on')).toBe(true);
    const row = el.querySelector('tbody tr') as HTMLElement;
    const text = row.textContent?.replace(/\s+/g, ' ') ?? '';
    expect(text).toContain('Vengeance 32GB');
    expect(text).toContain('RF-000007');
    expect(text).toContain('Corsair');
    expect(text).toContain('RAM');
    expect(text).toContain('Desktop DDR5');
    expect(text).toContain('Low stock');
    expect(text).toContain('11 Jan 2026, 12:10 am');
    expect([...row.querySelectorAll('td.num')].map((n) => n.textContent?.trim())).toEqual(['5', '3', '2', '5']);
    expect(row.querySelector('app-copy-button')).not.toBeNull();
    expect([...row.querySelectorAll('.row-actions button')].map((b) => b.textContent?.trim())).toEqual(['Restock', 'Adjust', 'Write off']);
  });

  it('writes filters to the URL, and clears the subcategory when the category changes', () => {
    const { c, navigate, respond } = setup({ categoryId: '10', subcategoryId: '100' });
    respond('/api/admin/inventory?categoryId=10&subcategoryId=100&page=0&size=20', inventoryPage());
    expect(c.subcategories().map((s) => s.name)).toEqual(['Desktop DDR5', 'Desktop DDR4']);

    c.filters.patchValue({ categoryId: 20 });
    c.applyFilters();
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({
      queryParams: { page: null, brandId: null, categoryId: 20, subcategoryId: null, status: null, sort: null },
    }));

    // same category as the URL, so the chosen subcategory stays
    c.filters.patchValue({ categoryId: 10, brandId: 2, status: 'OUT_OF_STOCK', sort: 'available_asc' });
    c.applyFilters();
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({
      queryParams: { page: null, brandId: 2, categoryId: 10, subcategoryId: 100, status: 'OUT_OF_STOCK', sort: 'available_asc' },
    }));

    c.filterByStatus('LOW_STOCK');
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { page: null, status: 'LOW_STOCK' } }));
    c.go(2);
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { page: 2 } }));
    c.clearAll();
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({
      queryParams: { page: null, q: null, brandId: null, categoryId: null, subcategoryId: null, status: null },
    }));
  });

  it('opens the adjust dialog for a row action, then reloads the table and says so after saving', () => {
    const { fixture, c, el, http, respond } = setup();
    respond('/api/admin/inventory?page=0&size=20', inventoryPage());
    (el.querySelector('.row-actions .link') as HTMLButtonElement).click(); // Restock
    fixture.detectChanges();
    expect(el.querySelector('app-stock-adjust-dialog')).not.toBeNull();
    expect(c.dialog()?.type).toBe('RESTOCK');

    c.onSaved();
    fixture.detectChanges();
    expect(c.notice()).toBe('Stock updated.');
    expect(el.querySelector('app-stock-adjust-dialog')).toBeNull();
    http.expectOne((r) => r.urlWithParams === '/api/admin/inventory?page=0&size=20').flush(inventoryPage([stockRow({ onHand: 15, available: 12 })]));
    fixture.detectChanges();
    expect(el.querySelector('tbody td.num')?.textContent?.trim()).toBe('15');
  });

  it('opens the detail drawer from the product name', () => {
    const { fixture, c, el, http, respond } = setup();
    respond('/api/admin/inventory?page=0&size=20', inventoryPage());
    (el.querySelector('button.name') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(c.drawerFor()).toBe(7);
    http.expectOne('/api/admin/inventory/7?movements=100').flush({ stock: stockRow(), movements: [], movementsTotal: 0 });
    fixture.detectChanges();
    expect(el.querySelector('app-inventory-drawer')).not.toBeNull();
  });

  it('exports the filtered list as a CSV download', () => {
    const { fixture, c, http, respond } = setup({ q: 'ram', status: 'LOW_STOCK' });
    respond('/api/admin/inventory?q=ram&status=LOW_STOCK&page=0&size=20', inventoryPage());
    const create = vi.fn().mockReturnValue('blob:csv');
    const revoke = vi.fn();
    Object.assign(URL, { createObjectURL: create, revokeObjectURL: revoke });
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);

    c.exportCsv();
    const request = http.expectOne((r) => r.url === '/api/admin/inventory/export');
    expect(request.request.params.get('q')).toBe('ram');
    expect(request.request.params.get('status')).toBe('LOW_STOCK');
    expect(request.request.params.has('page')).toBe(false);
    expect(request.request.responseType).toBe('blob');
    request.flush(new Blob(['SKU\r\n'], { type: 'text/csv' }));
    fixture.detectChanges();

    expect(create).toHaveBeenCalled();
    expect(click).toHaveBeenCalled();
    expect(revoke).toHaveBeenCalledWith('blob:csv');
    expect(c.exporting()).toBe(false);
    click.mockRestore();
  });

  it('shows a skeleton, an empty state and an error with retry', () => {
    const { fixture, c, el, http, params, respond } = setup({ q: 'nothing' });
    expect(el.querySelectorAll('tr.skeleton').length).toBeGreaterThan(0);
    respond('/api/admin/inventory?q=nothing&page=0&size=20', inventoryPage([], { totalElements: 0 }));
    expect(el.textContent).toContain('No products found');

    params.next(convertToParamMap({}));
    http.expectOne((r) => r.urlWithParams === '/api/admin/inventory?page=0&size=20')
      .flush({ message: 'down' }, { status: 503, statusText: 'Unavailable' });
    fixture.detectChanges();
    expect(c.error()).not.toBe('');
    expect(el.querySelector('[role=alert]')).not.toBeNull();
  });
});
