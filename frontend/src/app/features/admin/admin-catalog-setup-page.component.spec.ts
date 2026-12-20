import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { AdminCatalogSetupPageComponent } from './admin-catalog-setup-page.component';

const sub = (id: number, categoryId: number, name: string, displayOrder: number, active = true) => ({
  id,
  categoryId,
  name,
  slug: name.toLowerCase(),
  displayOrder,
  active,
});
const brands = [
  { id: 1, name: 'ASUS', slug: 'asus', active: true },
  { id: 2, name: 'Old Co', slug: 'old-co', active: false },
];
const categories = [
  {
    id: 10,
    name: 'RAM',
    slug: 'ram',
    description: 'Memory',
    displayOrder: 10,
    active: true,
    subcategories: [sub(100, 10, 'DDR4', 10), sub(101, 10, 'DDR5', 20), sub(102, 10, 'SO-DIMM', 30)],
  },
  { id: 20, name: 'Mouse', slug: 'mouse', description: null, displayOrder: 20, active: true, subcategories: [] },
  { id: 99, name: 'Uncategorised', slug: 'u', description: null, displayOrder: 9999, active: true, subcategories: [] },
];

function setup() {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(withInterceptors([apiErrorInterceptor])),
      provideHttpClientTesting(),
      provideRouter([]),
    ],
  });
  const http = TestBed.inject(HttpTestingController);
  const fixture = TestBed.createComponent(AdminCatalogSetupPageComponent);
  fixture.detectChanges();
  const loadLists = () => {
    http.expectOne('/api/brands?includeInactive=true').flush(brands);
    http.expectOne('/api/categories?includeInactive=true').flush(categories);
  };
  loadLists();
  return { fixture, component: fixture.componentInstance, http, loadLists };
}

describe('AdminCatalogSetupPageComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('loads inactive entries too and preselects the first category for subcategories', () => {
    const { component } = setup();
    expect(component.brands()).toHaveLength(2);
    expect(component.selectedCategoryId()).toBe(10);
    expect(component.subcategories().map((s) => s.name)).toEqual(['DDR4', 'DDR5', 'SO-DIMM']);
  });

  it('creates a brand and reloads the lists', () => {
    const { component, http, loadLists } = setup();
    component.newName.setValue('  Zotac ');
    component.create();
    const request = http.expectOne('/api/brands');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ name: 'Zotac' });
    request.flush({ id: 3, name: 'Zotac', slug: 'zotac', active: true });
    loadLists();
    expect(component.notice()).toContain('Zotac');
    expect(component.newName.value).toBe('');
  });

  it('shows a duplicate name against the field instead of a generic error', () => {
    const { component, http } = setup();
    component.newName.setValue('asus');
    component.create();
    http.expectOne('/api/brands').flush(
      {
        status: 409,
        code: 'CONFLICT',
        message: 'Brand already exists',
        fieldErrors: [{ field: 'name', message: 'A brand with this name already exists' }],
      },
      { status: 409, statusText: 'Conflict' },
    );
    expect(component.serverError(component.newName)).toContain('already exists');
    expect(component.error()).toBe('');
  });

  it('creates subcategories under the chosen category', () => {
    const { component, http, loadLists } = setup();
    component.show('subcategories');
    component.selectCategory('20');
    component.newName.setValue('Wireless');
    component.create();
    const request = http.expectOne('/api/categories/20/subcategories');
    expect(request.request.body).toEqual({ name: 'Wireless' });
    request.flush(sub(300, 20, 'Wireless', 10));
    loadLists();
  });

  it('renames a category without losing its description', () => {
    const { component, http, loadLists } = setup();
    component.show('categories');
    component.startEdit('category', 10, 'RAM');
    component.editName.setValue('Memory');
    component.saveEdit();
    const request = http.expectOne('/api/categories/10');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ name: 'Memory', description: 'Memory' });
    request.flush({ ...categories[0], name: 'Memory' });
    loadLists();
    expect(component.editing()).toBeNull();
  });

  it('shows the server message when a category cannot be deactivated', () => {
    const { component, http } = setup();
    component.deactivate('category', 10, 'RAM');
    const request = http.expectOne('/api/categories/10/deactivate');
    expect(request.request.method).toBe('PATCH');
    request.flush(
      { status: 409, code: 'CONFLICT', message: 'Category still has 3 active subcategories and 0 products; deactivate or reassign them first', fieldErrors: [] },
      { status: 409, statusText: 'Conflict' },
    );
    expect(component.error()).toContain('3 active subcategories');
  });

  it('reactivates through update with active=true', () => {
    const { component, http, loadLists } = setup();
    component.reactivate('brand', 2, 'Old Co');
    const request = http.expectOne('/api/brands/2');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ name: 'Old Co', active: true });
    request.flush({ ...brands[1], active: true });
    loadLists();
  });

  it('reorders by renumbering only the entries whose position changed', () => {
    const { component, http, loadLists } = setup();
    component.moveSubcategory(2, -1); // SO-DIMM above DDR5
    const first = http.expectOne('/api/subcategories/102');
    const second = http.expectOne('/api/subcategories/101');
    expect(first.request.body).toEqual({ name: 'SO-DIMM', displayOrder: 20 });
    expect(second.request.body).toEqual({ name: 'DDR5', displayOrder: 30 });
    http.expectNone('/api/subcategories/100');
    first.flush(sub(102, 10, 'SO-DIMM', 20));
    second.flush(sub(101, 10, 'DDR5', 30));
    loadLists();
    expect(component.notice()).toBe('Order saved.');
  });

  it('never moves the Uncategorised fallback and ignores moves past the ends', () => {
    const { component, http } = setup();
    expect(component.canMoveCategory(categories[2])).toBe(false);
    component.moveCategory(0, -1);
    component.moveCategory(1, 1); // Mouse down would swap with Uncategorised
    component.moveSubcategory(0, -1);
    http.expectNone((request) => request.method === 'PUT');
  });
});
