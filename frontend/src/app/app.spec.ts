import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { CurrencyPipe, DATE_PIPE_DEFAULT_OPTIONS } from '@angular/common';
import { DEFAULT_CURRENCY_CODE, LOCALE_ID } from '@angular/core';
import { App } from './app';
import { appConfig } from './app.config';
import { AuthState } from './core/services/auth-state.service';

describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [...appConfig.providers, provideHttpClientTesting()],
    }).compileComponents();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(App);
    TestBed.inject(HttpTestingController)
      .expectOne('/api/auth/refresh')
      .flush({ status: 401, code: 'UNAUTHORIZED' }, { status: 401, statusText: 'Unauthorized' });
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('should render the site brand', async () => {
    const fixture = TestBed.createComponent(App);
    TestBed.inject(HttpTestingController)
      .expectOne('/api/auth/refresh')
      .flush({ status: 401, code: 'UNAUTHORIZED' }, { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('.brand')?.textContent).toContain('field&form');
  });

  it('restores the session from the refresh cookie before routing', async () => {
    const fixture = TestBed.createComponent(App);
    const request = TestBed.inject(HttpTestingController).expectOne('/api/auth/refresh');
    expect(request.request.withCredentials).toBe(true);
    expect(request.request.headers.get('X-Requested-With')).toBe('XMLHttpRequest');
    request.flush({
      id: 1,
      name: 'Test User',
      email: 'user@example.com',
      token: 'header.eyJyb2xlIjoiUk9MRV9VU0VSIn0.signature',
    });
    await fixture.whenStable();
    expect(TestBed.inject(AuthState).isAuthenticated()).toBe(true);
  });

  it('formats currency using Indian rupees and digit grouping', () => {
    expect(TestBed.inject(LOCALE_ID)).toBe('en-IN');
    expect(TestBed.inject(DEFAULT_CURRENCY_CODE)).toBe('INR');
    expect(TestBed.inject(DATE_PIPE_DEFAULT_OPTIONS)).toEqual({ timezone: '+0530' });
    const formatted = new CurrencyPipe(
      TestBed.inject(LOCALE_ID),
      TestBed.inject(DEFAULT_CURRENCY_CODE),
    ).transform(123456.78);
    expect(formatted).toContain('₹');
    expect(formatted).toContain('1,23,456.78');
  });
});
