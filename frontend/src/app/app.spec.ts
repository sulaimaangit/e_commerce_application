import { TestBed } from '@angular/core/testing';
import { CurrencyPipe, DATE_PIPE_DEFAULT_OPTIONS } from '@angular/common';
import { DEFAULT_CURRENCY_CODE, LOCALE_ID } from '@angular/core';
import { App } from './app';
import { appConfig } from './app.config';

describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [...appConfig.providers],
    }).compileComponents();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('should render the site brand', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('.brand')?.textContent).toContain('field&form');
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
