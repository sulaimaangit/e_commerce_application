import { ParamMap } from '@angular/router';
import { ProductQuery, ProductSort } from '../../core/models/api.models';

export const SORT_OPTIONS: { value: ProductSort; label: string }[] = [
  { value: 'name', label: 'Name A–Z' },
  { value: 'price_asc', label: 'Price: low to high' },
  { value: 'price_desc', label: 'Price: high to low' },
  { value: 'newest', label: 'Newest first' },
];

function positiveInt(value: string | null): number | undefined {
  if (value === null || !/^\d+$/.test(value)) return undefined;
  const parsed = Number(value);
  return parsed > 0 ? parsed : undefined;
}

function price(value: string | null): number | undefined {
  if (value === null || value.trim() === '') return undefined;
  const parsed = Number(value);
  return Number.isFinite(parsed) && parsed >= 0 ? parsed : undefined;
}

/** Reads the catalog URL; anything malformed is ignored rather than sent to the API. */
export function parseCatalogQuery(params: ParamMap): ProductQuery {
  const sort = params.get('sort');
  const brandIds = params
    .getAll('brandId')
    .map(positiveInt)
    .filter((id): id is number => id !== undefined);
  const page = Number(params.get('page'));
  return {
    categoryId: positiveInt(params.get('categoryId')),
    subcategoryId: positiveInt(params.get('subcategoryId')),
    brandIds: [...new Set(brandIds)],
    minPrice: price(params.get('minPrice')),
    maxPrice: price(params.get('maxPrice')),
    inStock: params.get('inStock') === 'true' ? true : undefined,
    q: params.get('q')?.trim() || undefined,
    sort: SORT_OPTIONS.some((option) => option.value === sort) ? (sort as ProductSort) : undefined,
    page: Number.isInteger(page) && page > 0 ? page : 0,
  };
}

export function hasActiveFilters(query: ProductQuery): boolean {
  return !!(
    query.categoryId ||
    query.subcategoryId ||
    query.brandIds?.length ||
    query.minPrice !== undefined ||
    query.maxPrice !== undefined ||
    query.inStock ||
    query.q
  );
}
