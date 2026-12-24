import { HttpEvent, HttpInterceptorFn, HttpResponse } from '@angular/common/http';
import { Observable, filter, finalize, of, share, tap } from 'rxjs';

const cache = new Map<string, { response: HttpResponse<unknown>; expires: number }>();
/** Requests on the wire, so the header, home and catalog asking for the same list at once share one call. */
const inFlight = new Map<string, Observable<HttpEvent<unknown>>>();
/** Writes to any of these change what a cached product list or facet count would show. */
const CATALOG_PREFIXES = ['/api/products', '/api/brands', '/api/categories', '/api/subcategories'];
const TTL_MS = 60_000;

/** Public catalogue reads: products (any query) and the shop's brand and category lists (not the admin ones). */
function cacheable(url: string, params: { has(name: string): boolean }): boolean {
  if (url.startsWith('/api/products')) return true;
  return (url === '/api/brands' || url === '/api/categories') && !params.has('includeInactive');
}

export const getCacheInterceptor: HttpInterceptorFn = (request, next) => {
  if (request.method !== 'GET') {
    if (!CATALOG_PREFIXES.some((prefix) => request.url.startsWith(prefix))) return next(request);
    return next(request).pipe(
      tap((event) => {
        if (event instanceof HttpResponse && event.ok) clearGetCache();
      }),
    );
  }
  if (!cacheable(request.url, request.params)) return next(request);
  const key = request.urlWithParams;
  const hit = cache.get(key);
  if (hit && hit.expires > Date.now()) return of(hit.response.clone());
  const pending = inFlight.get(key);
  if (pending) return pending;
  const shared = next(request).pipe(
    tap((event) => {
      if (event instanceof HttpResponse && event.status === 200)
        cache.set(key, { response: event.clone(), expires: Date.now() + TTL_MS });
    }),
    finalize(() => inFlight.delete(key)),
    share(),
  );
  inFlight.set(key, shared);
  return shared.pipe(filter((event) => event instanceof HttpResponse || event.type === 0));
};

/** Test hook: the cache is module state, so specs reset it between cases. */
export function clearGetCache(): void {
  cache.clear();
  inFlight.clear();
}
