import { registerLocaleData } from '@angular/common';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import localeEnIn from '@angular/common/locales/en-IN';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { InventoryDrawerComponent } from './inventory-drawer.component';
import { inventoryDetail, stockRow } from './testing/admin-fixtures';

registerLocaleData(localeEnIn);

function setup() {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(withInterceptors([apiErrorInterceptor])),
      provideHttpClientTesting(),
      { provide: LOCALE_ID, useValue: 'en-IN' },
    ],
  });
  const http = TestBed.inject(HttpTestingController);
  const fixture = TestBed.createComponent(InventoryDrawerComponent);
  fixture.componentRef.setInput('productId', 7);
  const changed = vi.fn();
  fixture.componentInstance.changed.subscribe(changed);
  fixture.detectChanges();
  const load = (detail = inventoryDetail()) => {
    http.expectOne('/api/admin/inventory/7?movements=100').flush(detail);
    fixture.detectChanges();
  };
  const el = fixture.nativeElement as HTMLElement;
  const text = () => el.textContent?.replace(/\s+/g, ' ') ?? '';
  return { fixture, c: fixture.componentInstance, http, load, el, text, changed };
}

describe('InventoryDrawerComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('shows the figures, status, threshold and the movement history in IST', () => {
    const { el, load, text } = setup();
    expect(el.querySelector('.skeleton')).not.toBeNull();
    load();

    expect(text()).toContain('Vengeance 32GB');
    expect(text()).toContain('RF-000007');
    expect(text()).toContain('Corsair');
    expect(text()).toContain('RAM › Desktop DDR5');
    expect(text()).toContain('In stock');
    expect([...el.querySelectorAll('.figures strong')].map((n) => n.textContent)).toEqual(['10', '3', '7']);
    expect((el.querySelector('#threshold') as HTMLInputElement).value).toBe('5');
    const rows = [...el.querySelectorAll('tbody tr')].map((r) => r.textContent?.replace(/\s+/g, ' ').trim());
    expect(rows).toHaveLength(2);
    expect(rows[0]).toContain('11 Jan 2026, 10:30 am'); // 05:00Z in IST
    expect(rows[0]).toContain('Reserved by order');
    expect(rows[0]).toContain('Order #55');
    expect(rows[0]).toContain('+3');
    expect(rows[0]).toContain('system');
    expect(rows[1]).toContain('Opening balance');
    expect(rows[1]).toContain('ops@rigforge.test');
    expect(text()).toContain('(2 total)');
  });

  it('opens the adjust dialog from an action and refreshes the panel and list after saving', () => {
    const { fixture, c, el, load, changed } = setup();
    load();
    (el.querySelector('.actions .button') as HTMLButtonElement).click(); // Restock
    fixture.detectChanges();
    expect(c.act()).toBe('RESTOCK');
    expect(el.querySelector('app-stock-adjust-dialog')).not.toBeNull();

    c.onSaved(inventoryDetail(stockRow({ onHand: 20, available: 17, version: 5 })));
    fixture.detectChanges();
    expect(c.act()).toBeNull();
    expect(c.detail()?.stock.onHand).toBe(20);
    expect(changed).toHaveBeenCalled();
    expect(el.querySelector('app-stock-adjust-dialog')).toBeNull();
  });

  it('saves a new low-stock threshold', () => {
    const { fixture, c, el, http, load, changed, text } = setup();
    load();
    expect(c.thresholdChanged()).toBe(false);
    // Through the real form: a form without [formGroup] would reload the page and never send this.
    const input = el.querySelector('#threshold') as HTMLInputElement;
    input.value = '12';
    input.dispatchEvent(new Event('input'));
    expect(c.thresholdChanged()).toBe(true);
    fixture.detectChanges();
    (el.querySelector('form.threshold button[type=submit]') as HTMLButtonElement).click();
    const request = http.expectOne('/api/admin/inventory/7/threshold');
    expect(request.request.method).toBe('PATCH');
    expect(request.request.body).toEqual({ lowStockThreshold: 12 });
    request.flush(stockRow({ lowStockThreshold: 12, status: 'LOW_STOCK' }));
    expect(changed).toHaveBeenCalled();
    http.expectOne('/api/admin/inventory/7?movements=100').flush(inventoryDetail(stockRow({ lowStockThreshold: 12, status: 'LOW_STOCK' })));
    fixture.detectChanges();
    expect(text()).toContain('Threshold saved.');
    expect(text()).toContain('Low stock');
  });

  it('rejects a negative threshold and shows server errors', () => {
    const { c, http, load } = setup();
    load();
    c.threshold.setValue(-1);
    c.saveThreshold();
    http.expectNone('/api/admin/inventory/7/threshold');
    c.threshold.setValue(3);
    c.saveThreshold();
    http.expectOne('/api/admin/inventory/7/threshold').flush({ message: 'nope' }, { status: 500, statusText: 'Error' });
    expect(c.error()).not.toBe('');
  });

  it('offers a retry when the product cannot be loaded', () => {
    const { fixture, c, http, el } = setup();
    http.expectOne('/api/admin/inventory/7?movements=100').flush({ message: 'Product not found' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    expect(c.error()).not.toBe('');
    (el.querySelector('[role=alert] + button') as HTMLButtonElement).click();
    http.expectOne('/api/admin/inventory/7?movements=100').flush(inventoryDetail());
    fixture.detectChanges();
    expect(c.detail()?.stock.sku).toBe('RF-000007');
  });
});
