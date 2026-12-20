import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, provideRouter } from '@angular/router';
import { AdminProductFormPageComponent } from './admin-product-form-page.component';

const product = {
  id: 7,
  name: 'Mug',
  description: null,
  price: 12.5,
  stockQuantity: 25,
  brand: 'Demo',
  category: 'Kitchen',
  subCategory: null,
  imageUrl: null,
};

function setup(id: string | null) {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter([]),
      {
        provide: ActivatedRoute,
        useValue: { snapshot: { paramMap: { get: () => id } } },
      },
    ],
  });
  const http = TestBed.inject(HttpTestingController);
  const router = TestBed.inject(Router);
  const navigate = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
  const fixture = TestBed.createComponent(AdminProductFormPageComponent);
  fixture.detectChanges();
  return { fixture, component: fixture.componentInstance, http, navigate };
}

describe('AdminProductFormPageComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('creates a product when there is no id in the route', () => {
    const { component, http, navigate } = setup(null);
    http.expectNone('/api/products/7');
    component.form.setValue({ ...component.form.getRawValue(), name: 'Pan', brand: 'B', category: 'C' });

    component.submit();

    const request = http.expectOne('/api/products');
    expect(request.request.method).toBe('POST');
    request.flush({ ...product, id: 8 });
    expect(navigate).toHaveBeenCalledWith('/admin/products');
  });

  it('loads the product, saves edits with PUT and returns to the list', () => {
    const { component, http, navigate } = setup('7');
    http.expectOne('/api/products/7').flush(product);
    expect(component.form.getRawValue().name).toBe('Mug');
    expect(component.form.getRawValue().description).toBe('');

    component.form.patchValue({ price: 15, stockQuantity: 40 });
    component.submit();

    const request = http.expectOne('/api/products/7');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toMatchObject({ name: 'Mug', price: 15, stockQuantity: 40 });
    request.flush({ ...product, price: 15, stockQuantity: 40 });
    expect(navigate).toHaveBeenCalledWith('/admin/products');
  });

  it('only deletes after the second confirmation click', () => {
    const { component, http, navigate } = setup('7');
    http.expectOne('/api/products/7').flush(product);

    component.askDelete();
    expect(component.confirmingDelete()).toBe(true);
    http.expectNone('/api/products/7');
    component.cancelDelete();
    expect(component.confirmingDelete()).toBe(false);

    component.askDelete();
    component.confirmDelete();
    const request = http.expectOne('/api/products/7');
    expect(request.request.method).toBe('DELETE');
    request.flush(null, { status: 204, statusText: 'No Content' });
    expect(navigate).toHaveBeenCalledWith('/admin/products');
  });

  it('keeps the product and shows the error when delete fails', () => {
    const { component, http, navigate } = setup('7');
    http.expectOne('/api/products/7').flush(product);

    component.askDelete();
    component.confirmDelete();
    http
      .expectOne('/api/products/7')
      .flush({ message: 'Not allowed' }, { status: 403, statusText: 'Forbidden' });

    expect(component.error()).not.toBe('');
    expect(component.deleting()).toBe(false);
    expect(navigate).not.toHaveBeenCalled();
  });
});
