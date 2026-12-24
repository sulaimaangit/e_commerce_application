import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { AddTaxonomyDialogComponent, TaxonomyKind } from './add-taxonomy-dialog.component';

function setup(kind: TaxonomyKind, categoryId: number | null = null) {
  TestBed.configureTestingModule({
    providers: [provideHttpClient(withInterceptors([apiErrorInterceptor])), provideHttpClientTesting()],
  });
  const http = TestBed.inject(HttpTestingController);
  const fixture = TestBed.createComponent(AddTaxonomyDialogComponent);
  fixture.componentRef.setInput('kind', kind);
  fixture.componentRef.setInput('categoryId', categoryId);
  const created: number[] = [];
  fixture.componentInstance.created.subscribe((id) => created.push(id));
  fixture.detectChanges();
  const el: HTMLElement = fixture.nativeElement;
  const submit = (name: string) => {
    const input = el.querySelector('#taxonomy-name') as HTMLInputElement;
    input.value = name;
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    (el.querySelector('button[type=submit]') as HTMLButtonElement).click();
    fixture.detectChanges();
  };
  return { fixture, http, el, created, submit };
}

describe('AddTaxonomyDialogComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('creates a subcategory under its category when the form is submitted', () => {
    const { http, created, submit } = setup('subcategory', 20);
    submit('Wireless');
    const request = http.expectOne('/api/categories/20/subcategories');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ name: 'Wireless' });
    request.flush({ id: 300, categoryId: 20, name: 'Wireless', slug: 'wireless', displayOrder: 10, active: true });
    expect(created).toEqual([300]);
  });

  it('creates brands and categories', () => {
    const { http, created, submit } = setup('brand');
    submit('Corsair');
    http.expectOne('/api/brands').flush({ id: 5, name: 'Corsair', slug: 'corsair', active: true });
    expect(created).toEqual([5]);
  });

  it('shows the server message for a duplicate name', () => {
    const { fixture, http, el, created, submit } = setup('category');
    submit('RAM');
    http
      .expectOne('/api/categories')
      .flush(
        { message: 'Validation failed', fieldErrors: [{ field: 'name', message: 'A category with this name already exists' }] },
        { status: 409, statusText: 'Conflict' },
      );
    fixture.detectChanges();
    expect(created).toEqual([]);
    expect(el.textContent).toContain('already exists');
  });
});
