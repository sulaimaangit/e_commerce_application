import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { clearGetCache, getCacheInterceptor } from './get-cache.interceptor';

describe('getCacheInterceptor', () => {
  let http: HttpClient;
  let controller: HttpTestingController;

  beforeEach(() => {
    clearGetCache();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([getCacheInterceptor])), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
  });
  afterEach(() => controller.verify());

  it('serves a repeated product list from the cache', () => {
    http.get('/api/products?page=0').subscribe();
    controller.expectOne('/api/products?page=0').flush({ content: [] });
    http.get('/api/products?page=0').subscribe();
    controller.expectNone('/api/products?page=0');
  });

  it.each([
    ['POST', '/api/products'],
    ['PUT', '/api/products/7'],
    ['DELETE', '/api/products/7'],
    ['POST', '/api/brands'],
    ['PATCH', '/api/categories/3/deactivate'],
    ['PUT', '/api/subcategories/4'],
  ])('drops cached lists after a successful %s %s', (method, url) => {
    http.get('/api/products?page=0').subscribe();
    controller.expectOne('/api/products?page=0').flush({ content: [] });

    http.request(method, url, { body: {} }).subscribe();
    controller.expectOne(url).flush({});

    http.get('/api/products?page=0').subscribe();
    controller.expectOne('/api/products?page=0').flush({ content: [] });
  });

  it('keeps the cache when a write fails', () => {
    http.get('/api/products?page=0').subscribe();
    controller.expectOne('/api/products?page=0').flush({ content: [] });

    http.put('/api/products/7', {}).subscribe({ error: () => undefined });
    controller.expectOne('/api/products/7').flush({}, { status: 409, statusText: 'Conflict' });

    http.get('/api/products?page=0').subscribe();
    controller.expectNone('/api/products?page=0');
  });

  it('does not cache non-product reads', () => {
    http.get('/api/brands').subscribe();
    controller.expectOne('/api/brands').flush([]);
    http.get('/api/brands').subscribe();
    controller.expectOne('/api/brands').flush([]);
  });
});
