import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { OrderService } from './order.service';

describe('OrderService', () => {
  let service: OrderService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(OrderService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('reuses a key across retryable failures and rotates after success', () => {
    const items = [{ productId: 7, quantity: 1 }];
    service.create(items).subscribe({ error: () => undefined });
    const first = http.expectOne('/api/orders');
    const key = first.request.headers.get('Idempotency-Key');
    expect(key).toMatch(
      /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i,
    );
    first.error(new ProgressEvent('error'));

    service.create(items).subscribe({ error: () => undefined });
    const timeoutRetry = http.expectOne('/api/orders');
    expect(timeoutRetry.request.headers.get('Idempotency-Key')).toBe(key);
    timeoutRetry.flush({}, { status: 408, statusText: 'Request Timeout' });

    service.create(items).subscribe({ error: () => undefined });
    const conflictRetry = http.expectOne('/api/orders');
    expect(conflictRetry.request.headers.get('Idempotency-Key')).toBe(key);
    conflictRetry.flush({}, { status: 409, statusText: 'Conflict' });

    service.create(items).subscribe();
    const successRetry = http.expectOne('/api/orders');
    expect(successRetry.request.headers.get('Idempotency-Key')).toBe(key);
    successRetry.flush({ id: 1 });

    service.create(items).subscribe();
    const nextAttempt = http.expectOne('/api/orders');
    expect(nextAttempt.request.headers.get('Idempotency-Key')).not.toBe(key);
    nextAttempt.flush({ id: 2 });
  });

  it('starts a new attempt after a definitive client failure', () => {
    service.create([{ productId: 7, quantity: 1 }]).subscribe({ error: () => undefined });
    const failed = http.expectOne('/api/orders');
    const key = failed.request.headers.get('Idempotency-Key');
    failed.flush({}, { status: 400, statusText: 'Bad Request' });

    service.create([{ productId: 7, quantity: 1 }]).subscribe();
    const retry = http.expectOne('/api/orders');
    expect(retry.request.headers.get('Idempotency-Key')).not.toBe(key);
    retry.flush({ id: 1 });
  });
});
