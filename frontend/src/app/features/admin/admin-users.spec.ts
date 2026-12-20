import { registerLocaleData } from '@angular/common';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import localeEnIn from '@angular/common/locales/en-IN';
import { LOCALE_ID } from '@angular/core';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { apiErrorInterceptor } from '../../core/interceptors/error-handler.interceptor';
import { AuthState } from '../../core/services/auth-state.service';
import { ConfirmService } from '../../core/services/confirm.service';
import { adminDetail, adminSummary, profile } from '../user/testing/user-fixtures';
import { AdminUserDetailPageComponent } from './admin-user-detail-page.component';
import { AdminUsersPageComponent, parseUserQuery } from './admin-users-page.component';

registerLocaleData(localeEnIn);

const page = (content = [adminSummary()], totalPages = 1) => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages,
});

function configure(route: object) {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(withInterceptors([apiErrorInterceptor])),
      provideHttpClientTesting(),
      provideRouter([]),
      { provide: LOCALE_ID, useValue: 'en-IN' },
      { provide: ActivatedRoute, useValue: route },
    ],
  });
  TestBed.inject(AuthState).setSession({
    id: 1,
    name: 'Ops',
    email: 'ops@rigforge.test',
    token: 'h.eyJyb2xlIjoiUk9MRV9BRE1JTiJ9.s',
  });
  return {
    http: TestBed.inject(HttpTestingController),
    navigate: vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true),
  };
}

describe('parseUserQuery', () => {
  it('keeps valid filters and drops anything unrecognised', () => {
    expect(
      parseUserQuery(convertToParamMap({ q: ' asha ', role: 'role_admin', status: 'ACTIVE', provider: 'google', page: '2' })),
    ).toEqual({ q: 'asha', role: 'ROLE_ADMIN', status: 'ACTIVE', provider: 'GOOGLE', page: 2 });
    expect(parseUserQuery(convertToParamMap({ role: 'ROOT', status: 'x', provider: 'facebook', page: '-3' }))).toEqual({
      q: undefined,
      role: undefined,
      status: undefined,
      provider: undefined,
      page: 0,
    });
  });
});

describe('AdminUsersPageComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());
  function setup(initial: Record<string, string> = {}) {
    const params = new BehaviorSubject(convertToParamMap(initial));
    const { http, navigate } = configure({ queryParamMap: params });
    const fixture = TestBed.createComponent(AdminUsersPageComponent);
    fixture.detectChanges();
    const respond = (url: string, body: object | null, error?: { status: number }) => {
      const request = http.expectOne((r) => r.urlWithParams === url);
      if (error) request.flush({ message: 'Could not load users.' }, { status: error.status, statusText: 'Error' });
      else request.flush(body);
      fixture.detectChanges();
    };
    return { fixture, c: fixture.componentInstance, el: fixture.nativeElement as HTMLElement, http, navigate, params, respond };
  }

  it('lists users with role, status, sign-in method and IST dates', () => {
    const { el, respond } = setup();
    expect(el.querySelectorAll('.skeleton').length).toBe(5);
    respond(
      '/api/users?page=0&size=20',
      page([
        adminSummary(),
        adminSummary({
          id: 6,
          name: 'Ravi',
          email: 'ravi@example.com',
          provider: 'GOOGLE',
          status: 'DEACTIVATED',
          role: 'ROLE_ADMIN',
          lastLoginAt: null,
        }),
      ]),
    );
    const rows = el.querySelectorAll('tbody tr');
    expect(rows.length).toBe(2);
    expect(rows[0].textContent).toContain('Asha Rao');
    expect(rows[0].textContent).toContain('Customer');
    expect(rows[0].textContent).toContain('Active');
    expect(rows[0].textContent).toContain('11 Jan 2026'); // 18:40 UTC is already the 11th in IST
    expect(rows[1].textContent).toContain('Administrator');
    expect(rows[1].textContent).toContain('Deactivated');
    expect(rows[1].textContent).toContain('Google');
    expect(rows[1].textContent).toContain('Never');
    expect(rows[0].querySelector('a')?.getAttribute('href')).toBe('/admin/users/5');
    expect(el.textContent).toContain('2 users');
  });

  it('turns the URL into the request', () => {
    const { respond } = setup({ q: 'asha', role: 'ROLE_ADMIN', status: 'ACTIVE', provider: 'GOOGLE', page: '1' });
    respond('/api/users?q=asha&role=ROLE_ADMIN&status=ACTIVE&provider=GOOGLE&page=1&size=20', page());
  });

  it('puts a changed filter in the URL and goes back to page one', () => {
    const { c, navigate, respond } = setup({ page: '2' });
    respond('/api/users?page=2&size=20', page());
    c.filters.patchValue({ role: 'ROLE_ADMIN' });
    c.applyFilters();
    expect(navigate).toHaveBeenLastCalledWith(
      [],
      expect.objectContaining({ queryParams: expect.objectContaining({ page: null, role: 'ROLE_ADMIN' }) }),
    );
  });

  it('debounces the search box', () => {
    vi.useFakeTimers();
    try {
      const { c, navigate, respond } = setup();
      respond('/api/users?page=0&size=20', page());
      c.search.setValue('a');
      c.search.setValue('as');
      c.search.setValue('asha');
      vi.advanceTimersByTime(299);
      expect(navigate).not.toHaveBeenCalled();
      vi.advanceTimersByTime(2);
      expect(navigate).toHaveBeenCalledTimes(1);
      expect(navigate).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: expect.objectContaining({ q: 'asha' }) }));
    } finally {
      vi.useRealTimers();
    }
  });

  it('paginates', () => {
    const { c, el, navigate, respond } = setup({ page: '1' });
    respond('/api/users?page=1&size=20', page([adminSummary()], 3));
    expect(el.textContent).toContain('Page 2 of 3');
    c.go(2);
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { page: 2 } }));
  });

  it('shows an empty state with a way to clear filters', () => {
    const { el, respond } = setup({ status: 'DEACTIVATED' });
    respond('/api/users?status=DEACTIVATED&page=0&size=20', page([]));
    expect(el.textContent).toContain('No users found');
    expect(el.textContent).toContain('Clear filters');
  });

  it('shows a retry on failure', () => {
    const { el, respond } = setup();
    respond('/api/users?page=0&size=20', null, { status: 500 });
    expect(el.querySelector('[role=alert]')).not.toBeNull();
    expect(el.textContent).toContain('Try again');
  });
});

describe('AdminUserDetailPageComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());
  function setup(id = '5') {
    const { http, navigate } = configure({ snapshot: { paramMap: convertToParamMap({ id }) } });
    const fixture = TestBed.createComponent(AdminUserDetailPageComponent);
    fixture.detectChanges();
    http.expectOne(`/api/users/${id}`).flush(adminDetail());
    fixture.detectChanges();
    return { fixture, c: fixture.componentInstance, http, navigate, confirm: TestBed.inject(ConfirmService), el: fixture.nativeElement as HTMLElement };
  }
  const button = (el: HTMLElement, text: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.trim() === text)!;

  it('shows the profile, addresses and a readable audit trail in IST', () => {
    const { el } = setup();
    expect(el.querySelector('h1')?.textContent).toContain('Asha Rao');
    expect(el.textContent).toContain('Email and password');
    expect(el.textContent).toContain('Saved addresses (1)');
    expect(el.textContent).toContain('Profile corrected by an administrator');
    expect(el.textContent).toContain('by ops@rigforge.test');
    expect(el.textContent).toContain('10:30'); // 05:00 UTC
  });

  it('only edits the name and phone, with the loaded version', () => {
    const { fixture, c, http } = setup();
    expect(Object.keys(c.form.controls)).toEqual(['name', 'phone']);
    c.form.patchValue({ name: 'Asha R.', phone: '' });
    c.form.markAsDirty();
    c.save();
    const request = http.expectOne('/api/users/5');
    expect(request.request.method).toBe('PATCH');
    expect(request.request.body).toEqual({ name: 'Asha R.', phone: null, version: 3 });
    request.flush(adminDetail({ profile: profile({ name: 'Asha R.', version: 4 }) }));
    fixture.detectChanges();
    expect(c.detail()?.profile.name).toBe('Asha R.');
    expect(c.form.dirty).toBe(false);
  });

  it('deactivates only after confirmation, then reloads', async () => {
    const { fixture, http, confirm, el } = setup();
    button(el, 'Deactivate').click();
    confirm.answer(false);
    await fixture.whenStable();
    http.expectNone('/api/users/5/deactivate');

    button(el, 'Deactivate').click();
    confirm.answer(true);
    await fixture.whenStable();
    http.expectOne('/api/users/5/deactivate').flush(adminSummary({ status: 'DEACTIVATED' }));
    http.expectOne('/api/users/5').flush(adminDetail({ status: 'DEACTIVATED' }));
    fixture.detectChanges();
    expect(button(el, 'Reactivate')).toBeTruthy();
  });

  it('shows why a deactivation was refused', async () => {
    const { fixture, c, http, confirm, el } = setup();
    button(el, 'Deactivate').click();
    confirm.answer(true);
    await fixture.whenStable();
    http.expectOne('/api/users/5/deactivate').flush(
      { status: 409, code: 'CONFLICT', message: 'At least one active administrator must remain', fieldErrors: [] },
      { status: 409, statusText: 'Conflict' },
    );
    fixture.detectChanges();
    expect(c.actionError()).toContain('active administrator');
  });

  it('offers no deactivate button on your own account', () => {
    const { http } = configure({ snapshot: { paramMap: convertToParamMap({ id: '1' }) } });
    const fixture = TestBed.createComponent(AdminUserDetailPageComponent);
    fixture.detectChanges();
    http.expectOne('/api/users/1').flush(adminDetail({ profile: profile({ id: 1 }) }));
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('your own account');
    expect([...el.querySelectorAll('button')].some((b) => b.textContent?.trim() === 'Deactivate')).toBe(false);
  });
});
