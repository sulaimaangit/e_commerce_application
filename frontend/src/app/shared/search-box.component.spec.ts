import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { SUGGEST_DEBOUNCE_MS, SearchBoxComponent } from './search-box.component';

const page = (names: string[]) => ({
  content: names.map((name, i) => ({ id: i + 1, name, brand: 'Intel', price: 10000 + i, stockQuantity: 3 })),
  page: 0,
  size: 6,
  totalElements: names.length,
  totalPages: 1,
});

describe('SearchBoxComponent', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    TestBed.inject(HttpTestingController).verify();
    vi.useRealTimers();
  });

  function setup() {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])] });
    const fixture = TestBed.createComponent(SearchBoxComponent);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const input = el.querySelector('input') as HTMLInputElement;
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const typeText = (value: string) => {
      input.value = value;
      input.dispatchEvent(new Event('input'));
      fixture.detectChanges();
      vi.advanceTimersByTime(SUGGEST_DEBOUNCE_MS);
      fixture.detectChanges();
    };
    const press = (key: string) => {
      input.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }));
      fixture.detectChanges();
    };
    return { fixture, el, input, navigate, typeText, press, http: TestBed.inject(HttpTestingController) };
  }

  it('waits for two characters, then suggests products as a listbox', () => {
    const { el, input, typeText, http, fixture } = setup();
    typeText('i');
    http.expectNone((r) => r.url === '/api/products');
    typeText('i5');
    http.expectOne((r) => r.url === '/api/products' && r.params.get('q') === 'i5').flush(page(['i5 12400', 'i5 13600K']));
    fixture.detectChanges();
    expect(input.getAttribute('aria-expanded')).toBe('true');
    expect(el.querySelectorAll('[role=option]')).toHaveLength(3); // two products and "see all"
    expect(el.textContent).toContain('2 suggestions available');
  });

  it('moves through suggestions with the arrow keys and opens the chosen product with Enter', () => {
    const { input, typeText, press, http, navigate, fixture } = setup();
    typeText('i5');
    http.expectOne((r) => r.url === '/api/products').flush(page(['i5 12400', 'i5 13600K']));
    fixture.detectChanges();
    press('ArrowDown');
    press('ArrowDown');
    expect(input.getAttribute('aria-activedescendant')).toBe('suggestion-1');
    press('Enter');
    expect(navigate).toHaveBeenCalledWith(['/catalog', 2]);
  });

  it('searches the catalog on submit and closes on Escape', () => {
    const { el, input, typeText, press, http, navigate, fixture } = setup();
    typeText('ryzen');
    http.expectOne((r) => r.url === '/api/products').flush(page([]));
    fixture.detectChanges();
    expect(el.textContent).toContain('No matching products');
    press('Escape');
    expect(input.getAttribute('aria-expanded')).toBe('false');
    el.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }));
    expect(navigate).toHaveBeenCalledWith(['/catalog'], { queryParams: { q: 'ryzen' } });
  });

  it('keeps working when suggestions cannot be loaded', () => {
    const { el, typeText, http, fixture } = setup();
    typeText('gpu');
    http.expectOne((r) => r.url === '/api/products').flush(null, { status: 503, statusText: 'Unavailable' });
    fixture.detectChanges();
    expect(el.querySelectorAll('[role=option]')).toHaveLength(1);
  });
});
