import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Page, Product } from '../../core/models/api.models';
import { ConfirmService } from '../../core/services/confirm.service';
import { ToastService } from '../../core/services/toast.service';
import { AdminProductsPageComponent } from './admin-products-page.component';

const product = (id: number, name: string): Product => ({
  id,
  name,
  description: null,
  price: 1000,
  stockQuantity: 3,
  brand: 'Intel',
  category: 'Processor (CPU)',
  subCategory: null,
  imageUrl: null,
  brandId: 1,
  categoryId: 4,
  subcategoryId: null,
});
const page = (content: Product[], over: Partial<Page<Product>> = {}): Page<Product> => ({
  content,
  page: 0,
  size: 12,
  totalElements: content.length,
  totalPages: 1,
  ...over,
});
const debounce = () => new Promise((resolve) => setTimeout(resolve, 350));

describe('AdminProductsPageComponent delete', () => {
  async function setup(first: Page<Product>) {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([]), { provide: LOCALE_ID, useValue: 'en-IN' }],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AdminProductsPageComponent);
    fixture.detectChanges();
    http.expectOne((r) => r.url === '/api/brands').flush([]);
    http.expectOne((r) => r.url === '/api/categories').flush([]);
    await debounce();
    http.expectOne((r) => r.url === '/api/products').flush(first);
    fixture.detectChanges();
    return {
      fixture,
      http,
      c: fixture.componentInstance,
      confirm: TestBed.inject(ConfirmService),
      toast: TestBed.inject(ToastService),
      el: fixture.nativeElement as HTMLElement,
    };
  }

  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('deletes a product after confirmation and reloads the list', async () => {
    const { fixture, http, confirm, toast, el } = await setup(page([product(7, 'i5 10400'), product(8, 'Ryzen 5')]));
    const ask = vi.spyOn(confirm, 'ask').mockResolvedValue(true);
    const show = vi.spyOn(toast, 'show');

    el.querySelector<HTMLButtonElement>('button[aria-label="Delete i5 10400"]')!.click();
    await fixture.whenStable();

    expect(ask).toHaveBeenCalledWith(expect.objectContaining({ title: 'Delete i5 10400?', danger: true }));
    const request = http.expectOne('/api/products/7');
    expect(request.request.method).toBe('DELETE');
    request.flush(null, { status: 204, statusText: 'No Content' });
    expect(show).toHaveBeenCalledWith('i5 10400 deleted.');
    http.expectOne((r) => r.url === '/api/products' && r.params.get('page') === '0').flush(page([product(8, 'Ryzen 5')]));
    fixture.detectChanges();
    expect(el.textContent).not.toContain('i5 10400');
  });

  it('does nothing when the admin cancels', async () => {
    const { fixture, confirm, el } = await setup(page([product(7, 'i5 10400')]));
    vi.spyOn(confirm, 'ask').mockResolvedValue(false);
    el.querySelector<HTMLButtonElement>('button[aria-label="Delete i5 10400"]')!.click();
    await fixture.whenStable();
    // verify() in afterEach fails if a DELETE was sent
  });

  it('steps back a page when the last product on a later page is deleted', async () => {
    const { fixture, http, confirm } = await setup(page([product(9, 'Last one')], { page: 1, totalPages: 2, totalElements: 13 }));
    vi.spyOn(confirm, 'ask').mockResolvedValue(true);
    await fixture.componentInstance.remove(product(9, 'Last one'));
    http.expectOne('/api/products/9').flush(null, { status: 204, statusText: 'No Content' });
    http.expectOne((r) => r.url === '/api/products' && r.params.get('page') === '0').flush(page([product(1, 'A')]));
  });

  it('shows the server message when the delete fails', async () => {
    const { fixture, http, confirm, toast, el } = await setup(page([product(7, 'i5 10400')]));
    vi.spyOn(confirm, 'ask').mockResolvedValue(true);
    const show = vi.spyOn(toast, 'show');
    el.querySelector<HTMLButtonElement>('button[aria-label="Delete i5 10400"]')!.click();
    await fixture.whenStable();
    http.expectOne('/api/products/7').flush({ message: 'Product not found' }, { status: 404, statusText: 'Not Found' });
    expect(show).toHaveBeenCalledWith(expect.stringMatching(/not found|could not delete/i));
  });
});
