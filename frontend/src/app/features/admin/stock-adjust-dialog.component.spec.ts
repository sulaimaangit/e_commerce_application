import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { StockChange } from './admin.models';
import { StockAdjustDialogComponent } from './stock-adjust-dialog.component';
import { inventoryDetail, stockRow } from './testing/admin-fixtures';

function setup(type: StockChange) {
  TestBed.configureTestingModule({
    providers: [provideHttpClient(withInterceptors([apiErrorInterceptor])), provideHttpClientTesting()],
  });
  const http = TestBed.inject(HttpTestingController);
  const fixture = TestBed.createComponent(StockAdjustDialogComponent);
  fixture.componentRef.setInput('row', stockRow()); // 10 on hand, 3 reserved, 7 available, version 4
  fixture.componentRef.setInput('type', type);
  const saved = vi.fn();
  const refreshed = vi.fn();
  const closed = vi.fn();
  fixture.componentInstance.saved.subscribe(saved);
  fixture.componentInstance.refreshed.subscribe(refreshed);
  fixture.componentInstance.closed.subscribe(closed);
  fixture.detectChanges();
  const c = fixture.componentInstance;
  const fill = (quantity: number | null, reason = 'Supplier delivery', note = '') => {
    c.form.setValue({ quantity, reason, note });
  };
  const text = () => (fixture.nativeElement as HTMLElement).textContent?.replace(/\s+/g, ' ') ?? '';
  return { fixture, c, http, fill, text, saved, refreshed, closed };
}

describe('StockAdjustDialogComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('requires a reason before it will review a change', () => {
    const { c, fill, fixture, text } = setup('RESTOCK');
    fill(5, '   ');
    c.review();
    fixture.detectChanges();
    expect(c.step()).toBe('edit');
    expect(text()).toContain('Enter a reason for this change.');
  });

  it('previews a restock and only sends it after the confirmation step', () => {
    const { c, http, fill, fixture, text, saved } = setup('RESTOCK');
    fill(5, ' Supplier delivery ', 'PO 1234');
    c.review();
    fixture.detectChanges();
    expect(c.step()).toBe('review');
    expect(text()).toContain('10 → 15');
    expect(text()).toContain('(+5)');
    expect(text()).toContain('available stock becomes 12');
    http.expectNone('/api/admin/inventory/7/adjustments');

    c.submit();
    const request = http.expectOne('/api/admin/inventory/7/adjustments');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      type: 'RESTOCK',
      quantity: 5,
      reason: 'Supplier delivery',
      note: 'PO 1234',
      expectedVersion: 4,
    });
    const detail = inventoryDetail(stockRow({ onHand: 15, available: 12, version: 5 }));
    request.flush(detail);
    expect(saved).toHaveBeenCalledWith(detail);
  });

  it('previews a write-off and a corrected count', () => {
    const writeOff = setup('WRITE_OFF');
    writeOff.fill(4);
    writeOff.c.review();
    writeOff.fixture.detectChanges();
    expect(writeOff.text()).toContain('10 → 6');
    expect(writeOff.text()).toContain('(-4)');
    TestBed.resetTestingModule();

    const adjust = setup('ADJUSTMENT');
    adjust.fill(12);
    adjust.c.review();
    adjust.fixture.detectChanges();
    expect(adjust.text()).toContain('10 → 12');
    expect(adjust.text()).toContain('available stock becomes 9');
  });

  it('blocks a change that would take on-hand below what open orders have reserved', () => {
    const { c, fill, fixture, text } = setup('WRITE_OFF');
    fill(8); // 10 - 8 = 2 < 3 reserved
    c.review();
    fixture.detectChanges();
    expect(c.step()).toBe('edit');
    expect(text()).toContain('cannot go below the 3 reserved by open orders');

    fill(7); // exactly the reserved units is fine
    c.review();
    expect(c.step()).toBe('review');
  });

  it('applies the per-type quantity rules', () => {
    const restock = setup('RESTOCK');
    restock.fill(0);
    restock.c.review();
    expect(restock.c.step()).toBe('edit');
    restock.fill(1.5);
    restock.c.review();
    expect(restock.c.step()).toBe('edit');
    TestBed.resetTestingModule();

    const adjust = setup('ADJUSTMENT');
    adjust.fill(10); // same as the current count
    adjust.c.review();
    adjust.fixture.detectChanges();
    expect(adjust.c.step()).toBe('edit');
    expect(adjust.text()).toContain('already the on-hand count');
    adjust.fill(3); // zero available is a legitimate count when 3 are reserved
    adjust.c.review();
    expect(adjust.c.step()).toBe('review');
  });

  it('offers to reload the latest numbers after a concurrent-edit conflict', () => {
    const { c, http, fill, fixture, text, refreshed, saved } = setup('RESTOCK');
    fill(5);
    c.review();
    c.submit();
    http
      .expectOne('/api/admin/inventory/7/adjustments')
      .flush(
        { status: 409, code: 'CONFLICT', message: "This product's stock was changed by someone else or by a new order. Reload and try again.", fieldErrors: [] },
        { status: 409, statusText: 'Conflict' },
      );
    fixture.detectChanges();
    expect(c.step()).toBe('edit');
    expect(c.stale()).toBe(true);
    expect(text()).toContain('changed by someone else');
    expect(text()).toContain('Reload latest numbers');

    c.reloadLatest();
    const latest = inventoryDetail(stockRow({ onHand: 12, version: 6 }));
    http.expectOne('/api/admin/inventory/7?movements=100').flush(latest);
    expect(refreshed).toHaveBeenCalledWith(latest);
    expect(saved).not.toHaveBeenCalled();
    expect(c.stale()).toBe(false);
  });

  it('shows the server\'s reason when it rejects the quantity', () => {
    const { c, http, fill, fixture, text } = setup('WRITE_OFF');
    fill(2);
    c.review();
    c.submit();
    http.expectOne('/api/admin/inventory/7/adjustments').flush(
      {
        status: 422,
        code: 'UNPROCESSABLE_ENTITY',
        message: 'On-hand stock cannot go below the 5 units reserved by open orders',
        fieldErrors: [{ field: 'quantity', message: 'Cannot go below the 5 reserved by open orders (on hand: 10)' }],
      },
      { status: 422, statusText: 'Unprocessable' },
    );
    fixture.detectChanges();
    expect(c.step()).toBe('edit');
    expect(text()).toContain('Cannot go below the 5 reserved by open orders');
  });

  it('can be dismissed without saving', () => {
    const { fixture, closed, http } = setup('RESTOCK');
    (fixture.nativeElement.querySelector('.buttons .button-secondary') as HTMLButtonElement).click();
    expect(closed).toHaveBeenCalled();
    http.expectNone('/api/admin/inventory/7/adjustments');
  });
});
