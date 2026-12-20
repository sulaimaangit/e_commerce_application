import { HttpInterceptorFn, HttpResponse } from '@angular/common/http';
import { of, tap } from 'rxjs';

const cache = new Map<string, { response: HttpResponse<unknown>; expires: number }>();
/** Writes to any of these change what a cached product list or facet count would show. */
const CATALOG_PREFIXES = ['/api/products', '/api/brands', '/api/categories', '/api/subcategories'];

export const getCacheInterceptor: HttpInterceptorFn = (request, next) => {
  if (request.method !== 'GET') {
    if (!CATALOG_PREFIXES.some((prefix) => request.url.startsWith(prefix))) return next(request);
    return next(request).pipe(
      tap((event) => {
        if (event instanceof HttpResponse && event.ok) cache.clear();
      }),
    );
  }
  if (!request.url.startsWith('/api/products')) return next(request);
  const key = request.urlWithParams;
  const hit = cache.get(key);
  if (hit && hit.expires > Date.now()) return of(hit.response.clone());
  return next(request).pipe(
    tap((event) => {
      if (event instanceof HttpResponse && event.status === 200)
        cache.set(key, { response: event.clone(), expires: Date.now() + 60_000 });
    }),
  );
};

/** Test hook: the cache is module state, so specs reset it between cases. */
export function clearGetCache(): void {
  cache.clear();
}
