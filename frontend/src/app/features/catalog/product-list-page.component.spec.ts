import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { clearGetCache } from '../../core/interceptors/get-cache.interceptor';
import { ProductListPageComponent } from './product-list-page.component';

const sub = (id: number, name: string) => ({
  id,
  categoryId: 10,
  name,
  slug: name,
  displayOrder: id,
  active: true,
});
const categories = [
  {
    id: 10,
    name: 'RAM',
    slug: 'ram',
    description: null,
    displayOrder: 10,
    active: true,
    subcategories: [sub(100, 'Desktop DDR5'), sub(101, 'Desktop DDR4'), sub(102, 'Laptop SO-DIMM')],
  },
  { id: 20, name: 'Mouse', slug: 'mouse', description: null, displayOrder: 20, active: true, subcategories: [] },
  { id: 30, name: 'UPS', slug: 'ups', description: null, displayOrder: 30, active: true, subcategories: [] },
];
const facets = {
  brands: [
    { id: 1, name: 'Corsair', count: 4 },
    { id: 2, name: 'Kingston', count: 2 },
  ],
  categories: [
    { id: 10, name: 'RAM', count: 6 },
    { id: 20, name: 'Mouse', count: 3 },
  ],
  subcategories: [
    { id: 100, categoryId: 10, name: 'Desktop DDR5', count: 4 },
    { id: 101, categoryId: 10, name: 'Desktop DDR4', count: 2 },
  ],
  minPrice: 1500,
  maxPrice: 24999,
};
const product = {
  id: 1,
  name: 'Vengeance 32GB',
  description: null,
  price: 8999,
  stockQuantity: 5,
  brand: 'Corsair',
  category: 'RAM',
  subCategory: 'Desktop DDR5',
  imageUrl: null,
  brandId: 1,
  categoryId: 10,
  subcategoryId: 100,
};

function setup(initial: Record<string, string | string[]> = {}) {
  clearGetCache();
  const params = new BehaviorSubject(convertToParamMap(initial));
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter([]),
      { provide: ActivatedRoute, useValue: { queryParamMap: params } },
    ],
  });
  const http = TestBed.inject(HttpTestingController);
  const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  const fixture = TestBed.createComponent(ProductListPageComponent);
  fixture.detectChanges();
  const respond = (match: string, body: object) =>
    http.expectOne((request) => request.urlWithParams === match).flush(body);
  const flushTaxonomy = () => {
    http.expectOne('/api/categories').flush(categories);
    http.expectOne('/api/brands').flush([
      { id: 1, name: 'Corsair', slug: 'corsair', active: true },
      { id: 2, name: 'Kingston', slug: 'kingston', active: true },
      { id: 9, name: 'Zotac', slug: 'zotac', active: true },
    ]);
  };
  return { fixture, component: fixture.componentInstance, http, navigate, params, respond, flushTaxonomy };
}
const page = { content: [product], page: 0, size: 12, totalElements: 1, totalPages: 1 };

describe('ProductListPageComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('loads products and facets for the filters in the URL', () => {
    const { component, respond, flushTaxonomy } = setup({
      categoryId: '10',
      subcategoryId: '100',
      brandId: ['1', '2'],
      minPrice: '1000',
      maxPrice: '20000',
      inStock: 'true',
      sort: 'price_asc',
      q: 'ddr5',
      page: '1',
    });
    flushTaxonomy();
    respond(
      '/api/products?categoryId=10&subcategoryId=100&brandId=1&brandId=2&minPrice=1000&maxPrice=20000&inStock=true&q=ddr5&sort=price_asc&page=1&size=12',
      page,
    );
    respond(
      '/api/products/facets?categoryId=10&subcategoryId=100&brandId=1&brandId=2&minPrice=1000&maxPrice=20000&inStock=true&q=ddr5',
      facets,
    );

    expect(component.loading()).toBe(false);
    expect(component.products()).toHaveLength(1);
    expect(component.total()).toBe(1);
    expect(component.filtered()).toBe(true);
    expect(component.search.value).toBe('ddr5');
    expect(component.priceForm.getRawValue()).toEqual({ min: 1000, max: 20000 });
  });

  it('builds the breadcrumb from the selected category and subcategory', () => {
    const { component, respond, flushTaxonomy } = setup({ categoryId: '10', subcategoryId: '100' });
    flushTaxonomy();
    respond('/api/products?categoryId=10&subcategoryId=100&page=0&size=12', page);
    respond('/api/products/facets?categoryId=10&subcategoryId=100', facets);

    expect(component.crumbs()).toEqual([
      { label: 'RAM', link: { categoryId: 10 } },
      { label: 'Desktop DDR5' },
    ]);
    expect(component.title()).toBe('Desktop DDR5');
  });

  it('lists categories and subcategories that have products, plus the selected ones', () => {
    const { component, respond, flushTaxonomy } = setup({ categoryId: '10' });
    flushTaxonomy();
    respond('/api/products?categoryId=10&page=0&size=12', page);
    respond('/api/products/facets?categoryId=10', facets);

    expect(component.categoryOptions().map((o) => o.category.name)).toEqual(['RAM', 'Mouse']);
    expect(component.subcategoryOptions().map((o) => [o.sub.name, o.count])).toEqual([
      ['Desktop DDR5', 4],
      ['Desktop DDR4', 2],
    ]);
    expect(component.brandOptions().map((b) => [b.name, b.count])).toEqual([
      ['Corsair', 4],
      ['Kingston', 2],
    ]);
  });

  it('keeps a selected brand with no matches visible so it can be unticked', () => {
    const { component, respond, flushTaxonomy } = setup({ brandId: '9' });
    flushTaxonomy();
    respond('/api/products?brandId=9&page=0&size=12', { ...page, content: [], totalElements: 0 });
    respond('/api/products/facets?brandId=9', { ...facets, brands: [] });

    expect(component.brandOptions()).toEqual([{ id: 9, name: 'Zotac', count: 0 }]);
  });

  it('writes filter changes to the URL and returns to the first page', () => {
    const { component, navigate, respond, flushTaxonomy } = setup({ brandId: '1', page: '3' });
    flushTaxonomy();
    respond('/api/products?brandId=1&page=3&size=12', page);
    respond('/api/products/facets?brandId=1', facets);

    component.toggleBrand(2, true);
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({
      queryParams: { page: null, brandId: [1, 2] },
      queryParamsHandling: 'merge',
    }));
    component.toggleBrand(1, false);
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({
      queryParams: { page: null, brandId: null },
    }));
    component.selectCategory(20);
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({
      queryParams: { page: null, categoryId: 20, subcategoryId: null },
    }));
    component.toggleInStock(true);
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({
      queryParams: { page: null, inStock: 'true' },
    }));
    component.setSort('newest');
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({
      queryParams: { page: null, sort: 'newest' },
    }));
    component.setSort('name');
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({
      queryParams: { page: null, sort: null },
    }));
    component.go(2);
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { page: 2 } }));
  });

  it('validates the price range before touching the URL', () => {
    const { component, navigate, respond, flushTaxonomy } = setup();
    flushTaxonomy();
    respond('/api/products?page=0&size=12', page);
    respond('/api/products/facets', facets);

    component.priceForm.setValue({ min: 5000, max: 1000 });
    component.applyPrice();
    expect(component.priceError()).toContain('above the maximum');
    expect(navigate).not.toHaveBeenCalled();

    component.priceForm.setValue({ min: -1, max: null });
    component.applyPrice();
    expect(component.priceError()).toContain('negative');

    component.priceForm.setValue({ min: 1000, max: 5000 });
    component.applyPrice();
    expect(component.priceError()).toBe('');
    expect(navigate).toHaveBeenCalledWith([], expect.objectContaining({
      queryParams: { page: null, minPrice: 1000, maxPrice: 5000 },
    }));
  });

  it('clears every filter at once', () => {
    const { component, navigate, respond, flushTaxonomy } = setup({ categoryId: '10', q: 'x' });
    flushTaxonomy();
    respond('/api/products?categoryId=10&q=x&page=0&size=12', page);
    respond('/api/products/facets?categoryId=10&q=x', facets);

    component.clearAll();
    expect(navigate).toHaveBeenCalledWith([], expect.objectContaining({
      queryParams: {
        page: null,
        categoryId: null,
        subcategoryId: null,
        brandId: null,
        minPrice: null,
        maxPrice: null,
        inStock: null,
        q: null,
      },
    }));
  });

  it('reloads when the URL changes and shows the error when loading fails', () => {
    const { component, params, respond, http, flushTaxonomy } = setup();
    flushTaxonomy();
    respond('/api/products?page=0&size=12', page);
    respond('/api/products/facets', facets);

    params.next(convertToParamMap({ categoryId: '20' }));
    http
      .expectOne((request) => request.urlWithParams === '/api/products?categoryId=20&page=0&size=12')
      .flush({ message: 'boom' }, { status: 500, statusText: 'Server Error' });
    http.expectOne((request) => request.urlWithParams === '/api/products/facets?categoryId=20').flush(facets);

    expect(component.error()).not.toBe('');
    expect(component.products()).toEqual([]);
  });
});
