import { convertToParamMap } from '@angular/router';
import { hasActiveFilters, parseCatalogQuery } from './catalog-query';
import { productParams } from './product.service';

describe('catalog query', () => {
  it('reads every filter from the URL, including repeated brandId', () => {
    const query = parseCatalogQuery(
      convertToParamMap({
        categoryId: '4',
        subcategoryId: '9',
        brandId: ['3', '5', '3'],
        minPrice: '1000',
        maxPrice: '50000',
        inStock: 'true',
        q: '  ddr5 ',
        sort: 'price_asc',
        page: '2',
      }),
    );
    expect(query).toEqual({
      categoryId: 4,
      subcategoryId: 9,
      brandIds: [3, 5],
      minPrice: 1000,
      maxPrice: 50000,
      inStock: true,
      q: 'ddr5',
      sort: 'price_asc',
      page: 2,
    });
  });

  it('ignores malformed values instead of forwarding them to the API', () => {
    const query = parseCatalogQuery(
      convertToParamMap({
        categoryId: 'abc',
        subcategoryId: '-3',
        brandId: ['x', '0', '7'],
        minPrice: '-5',
        maxPrice: 'cheap',
        inStock: 'maybe',
        sort: 'random',
        page: '-1',
      }),
    );
    expect(query).toMatchObject({ brandIds: [7], page: 0 });
    expect(query.categoryId).toBeUndefined();
    expect(query.subcategoryId).toBeUndefined();
    expect(query.minPrice).toBeUndefined();
    expect(query.maxPrice).toBeUndefined();
    expect(query.inStock).toBeUndefined();
    expect(query.sort).toBeUndefined();
  });

  it('knows when no filter is active', () => {
    expect(hasActiveFilters(parseCatalogQuery(convertToParamMap({})))).toBe(false);
    expect(hasActiveFilters(parseCatalogQuery(convertToParamMap({ page: '3', sort: 'newest' })))).toBe(false);
    expect(hasActiveFilters(parseCatalogQuery(convertToParamMap({ minPrice: '0' })))).toBe(true);
  });

  it('maps the query onto API parameter names', () => {
    expect(
      productParams({ categoryId: 1, brandIds: [2, 3], q: ' gpu ', inStock: false, sort: 'newest', page: 0, size: 12 }),
    ).toEqual({
      categoryId: 1,
      subcategoryId: undefined,
      brandId: [2, 3],
      minPrice: undefined,
      maxPrice: undefined,
      inStock: false,
      q: 'gpu',
      sort: 'newest',
      page: 0,
      size: 12,
    });
    expect(productParams({ brandIds: [] })['brandId']).toBeUndefined();
  });
});
