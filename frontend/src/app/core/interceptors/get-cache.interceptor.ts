import { HttpInterceptorFn, HttpResponse } from '@angular/common/http';
import { of, tap } from 'rxjs';

const cache = new Map<string, { response: HttpResponse<unknown>; expires: number }>();
export const getCacheInterceptor: HttpInterceptorFn = (request, next) => {
  if (request.method !== 'GET' || !request.url.startsWith('/api/products')) return next(request);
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
