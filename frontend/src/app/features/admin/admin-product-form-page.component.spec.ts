import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, provideRouter } from '@angular/router';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { ADD_NEW, AdminProductFormPageComponent } from './admin-product-form-page.component';

const brands = [
  { id: 1, name: 'Corsair', slug: 'corsair', active: true },
  { id: 2, name: 'Retired', slug: 'retired', active: false },
];
const sub = (id: number, categoryId: number, name: string, active = true) => ({
  id,
  categoryId,
  name,
  slug: name.toLowerCase(),
  displayOrder: id,
  active,
});
const categories = [
  {
    id: 10,
    name: 'RAM',
    slug: 'ram',
    description: null,
    displayOrder: 10,
    active: true,
    subcategories: [sub(100, 10, 'Desktop DDR5'), sub(101, 10, 'Desktop DDR4')],
  },
  { id: 20, name: 'Mouse', slug: 'mouse', description: null, displayOrder: 20, active: true, subcategories: [] },
];
const product = {
  id: 7,
  name: 'Vengeance',
  description: null,
  price: 8999,
  stockQuantity: 25,
  brand: 'Corsair',
  category: 'RAM',
  subCategory: 'Desktop DDR5',
  imageUrl: null,
  brandId: 1,
  categoryId: 10,
  subcategoryId: 100,
};

function setup(id: string | null) {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(withInterceptors([apiErrorInterceptor])),
      provideHttpClientTesting(),
      provideRouter([]),
      { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => id } } } },
    ],
  });
  const http = TestBed.inject(HttpTestingController);
  const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
  const fixture = TestBed.createComponent(AdminProductFormPageComponent);
  fixture.detectChanges();
  http.expectOne('/api/brands?includeInactive=true').flush(brands);
  http.expectOne('/api/categories?includeInactive=true').flush(categories);
  return { fixture, component: fixture.componentInstance, http, navigate };
}

describe('AdminProductFormPageComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('requires a brand and category and sends ids when creating', () => {
    const { component, http, navigate } = setup(null);
    component.form.patchValue({ name: 'Mouse X', price: 999 });
    component.submit();
    http.expectNone('/api/products');
    expect(component.form.controls.brandId.invalid).toBe(true);

    component.form.patchValue({ brandId: 1, categoryId: 20 });
    component.submit();

    const request = http.expectOne('/api/products');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toMatchObject({ brandId: 1, categoryId: 20, subcategoryId: null });
    request.flush({ ...product, id: 8 });
    expect(navigate).toHaveBeenCalledWith('/admin/products');
  });

  it('filters subcategories by category and clears the choice when the category changes', () => {
    const { component } = setup(null);
    expect(component.form.controls.subcategoryId.disabled).toBe(true);

    component.form.controls.categoryId.setValue(10);
    expect(component.form.controls.subcategoryId.enabled).toBe(true);
    expect(component.subcategoryOptions().map((s) => s.name)).toEqual(['Desktop DDR5', 'Desktop DDR4']);

    component.form.controls.subcategoryId.setValue(101);
    component.form.controls.categoryId.setValue(20);
    expect(component.subcategoryOptions()).toEqual([]);
    expect(component.form.controls.subcategoryId.enabled).toBe(true);
    expect(component.form.controls.subcategoryId.value).toBeNull();
  });

  it('does not offer inactive brands unless the product already uses one', () => {
    const { component } = setup(null);
    expect(component.brandOptions().map((b) => b.name)).toEqual(['Corsair']);
  });

  it('opens the add dialog for "+ Add new", keeps the old selection, then selects the new record', () => {
    const { component, http } = setup(null);
    component.form.controls.brandId.setValue(1);

    component.form.controls.brandId.setValue(ADD_NEW);
    expect(component.dialog()).toBe('brand');
    expect(component.form.controls.brandId.value).toBe(1);

    component.onCreated(3);
    http
      .expectOne('/api/brands?includeInactive=true')
      .flush([...brands, { id: 3, name: 'Zotac', slug: 'zotac', active: true }]);
    expect(component.dialog()).toBeNull();
    expect(component.form.controls.brandId.value).toBe(3);
    expect(component.brandOptions().map((b) => b.name)).toContain('Zotac');
  });

  it('needs a category before a subcategory can be added', () => {
    const { component } = setup(null);
    component.form.controls.subcategoryId.enable();
    component.form.controls.subcategoryId.setValue(ADD_NEW);
    expect(component.dialog()).toBeNull();

    component.form.controls.categoryId.setValue(10);
    component.form.controls.subcategoryId.setValue(ADD_NEW);
    expect(component.dialog()).toBe('subcategory');
  });

  it('loads the product, saves edits with PUT and returns to the list', () => {
    const { component, http, navigate } = setup('7');
    http.expectOne('/api/products/7').flush(product);
    expect(component.form.getRawValue()).toMatchObject({ brandId: 1, categoryId: 10, subcategoryId: 100 });

    component.form.patchValue({ price: 9500, stockQuantity: 40 });
    component.submit();

    const request = http.expectOne('/api/products/7');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toMatchObject({ name: 'Vengeance', brandId: 1, price: 9500 });
    request.flush({ ...product, price: 9500 });
    expect(navigate).toHaveBeenCalledWith('/admin/products');
  });

  it('loads and saves gallery images and specifications', () => {
    const { component, http, fixture } = setup('7');
    http.expectOne('/api/products/7').flush({
      ...product,
      images: ['https://img.example/a.png'],
      specs: [{ label: 'Speed', value: '6000 MT/s' }],
    });
    fixture.detectChanges();
    expect(component.form.controls.images.value).toBe('https://img.example/a.png');
    expect(component.form.controls.specs.length).toBe(1);

    component.form.controls.images.setValue('https://img.example/a.png\n  https://img.example/b.png \n');
    component.addSpec('Capacity', '32 GB');
    component.addSpec(); // left empty: ignored
    component.form.controls.specs.at(2).markAsUntouched();
    component.form.controls.specs.removeAt(2);
    component.submit();

    const request = http.expectOne('/api/products/7');
    expect(request.request.body).toMatchObject({
      images: ['https://img.example/a.png', 'https://img.example/b.png'],
      specs: [
        { label: 'Speed', value: '6000 MT/s' },
        { label: 'Capacity', value: '32 GB' },
      ],
    });
    request.flush(product);
  });

  it('rejects gallery lines that are not web addresses and half-filled specifications', () => {
    const { component, http } = setup(null);
    component.form.patchValue({ name: 'X', brandId: 1, categoryId: 20, images: 'not-a-url' });
    component.submit();
    expect(component.form.controls.images.errors).toEqual({ galleryUrl: true });
    component.form.controls.images.setValue('');
    component.addSpec('Cores', '');
    component.submit();
    http.expectNone('/api/products');
    component.removeSpec(0);
    component.submit();
    http.expectOne('/api/products').flush(product);
  });

  it('maps server field errors such as a mismatched subcategory onto the form', () => {
    const { component, http } = setup(null);
    component.form.patchValue({ name: 'X', brandId: 1, categoryId: 10, subcategoryId: 100 });
    component.submit();
    http.expectOne('/api/products').flush(
      {
        status: 400,
        code: 'VALIDATION_FAILED',
        message: 'Validation failed',
        fieldErrors: [{ field: 'subcategoryId', message: 'Subcategory does not belong to the selected category' }],
      },
      { status: 400, statusText: 'Bad Request' },
    );
    expect(component.form.controls.subcategoryId.getError('server')).toContain('does not belong');
  });

  it('only deletes after the second confirmation click', () => {
    const { component, http, navigate } = setup('7');
    http.expectOne('/api/products/7').flush(product);

    component.askDelete();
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
    http.expectOne('/api/products/7').flush({ message: 'Not allowed' }, { status: 403, statusText: 'Forbidden' });

    expect(component.error()).not.toBe('');
    expect(component.deleting()).toBe(false);
    expect(navigate).not.toHaveBeenCalled();
  });
});
