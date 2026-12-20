import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ShellComponent } from './shell.component';

const sub = (id: number, name: string) => ({
  id,
  categoryId: 10,
  name,
  slug: name,
  displayOrder: id,
  active: true,
});
const category = (id: number, name: string, subcategories: ReturnType<typeof sub>[], active = true) => ({
  id,
  name,
  slug: name.toLowerCase(),
  description: null,
  displayOrder: id,
  active,
  subcategories,
});

describe('ShellComponent category menu', () => {
  function setup() {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ShellComponent);
    fixture.detectChanges();
    return { fixture, http, el: fixture.nativeElement as HTMLElement };
  }

  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('lists categories with subcategories only where they exist', async () => {
    const { fixture, http, el } = setup();
    http.expectOne('/api/categories').flush([
      category(10, 'RAM', [sub(100, 'Desktop DDR5'), sub(101, 'Desktop DDR4')]),
      category(20, 'Mouse', []),
      category(30, 'Retired', [], false),
    ]);
    fixture.componentInstance.catalogOpen.set(true);
    fixture.detectChanges();

    const groups = [...el.querySelectorAll('.category-group')];
    expect(groups.map((g) => g.querySelector('.category-title')?.textContent?.trim())).toEqual(['RAM', 'Mouse']);
    expect(groups[0].querySelectorAll('li a')).toHaveLength(2);
    expect(groups[1].querySelector('ul')).toBeNull();
    const links = [...el.querySelectorAll<HTMLAnchorElement>('.category-group a')].map((a) => a.getAttribute('href'));
    expect(links).toContain('/catalog?categoryId=10&subcategoryId=100');
    expect(links).toContain('/catalog?categoryId=20');
  });

  it('shows the RigForge brand and hides the menu toggle when the catalog is unreachable', () => {
    const { fixture, http, el } = setup();
    http.expectOne('/api/categories').flush(null, { status: 503, statusText: 'Unavailable' });
    fixture.detectChanges();
    expect(el.querySelector('.brand')?.textContent).toContain('RigForge');
    expect(el.querySelector('.category-toggle')).toBeNull();
    expect(el.querySelector('footer')?.textContent).toContain('RigForge');
  });

  it('closes the menu on Escape and after choosing a link', () => {
    const { fixture, http, el } = setup();
    http.expectOne('/api/categories').flush([category(10, 'RAM', [sub(100, 'Desktop DDR5')])]);
    fixture.detectChanges();
    const toggle = el.querySelector<HTMLButtonElement>('.category-toggle')!;
    toggle.click();
    fixture.detectChanges();
    expect(el.querySelector('.category-menu')).not.toBeNull();
    expect(toggle.getAttribute('aria-expanded')).toBe('true');

    el.querySelector('header')!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    fixture.detectChanges();
    expect(el.querySelector('.category-menu')).toBeNull();
  });
});
