import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { apiErrorInterceptor } from '../../../core/interceptors/error-handler.interceptor';
import { AuthState } from '../../../core/services/auth-state.service';
import { ConfirmService } from '../../../core/services/confirm.service';
import { googleOnly, profile } from '../testing/user-fixtures';
import { AccountPageComponent, unsavedChangesGuard } from './account-page.component';

function setup(query: Record<string, string> = {}) {
  const params = new BehaviorSubject(convertToParamMap(query));
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(withInterceptors([apiErrorInterceptor])),
      provideHttpClientTesting(),
      provideRouter([]),
      { provide: ActivatedRoute, useValue: { queryParamMap: params } },
    ],
  });
  TestBed.inject(AuthState).setSession({
    id: 5,
    name: 'Asha Rao',
    email: 'asha@example.com',
    token: 'h.eyJyb2xlIjoiUk9MRV9VU0VSIn0.s',
  });
  const http = TestBed.inject(HttpTestingController);
  const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  const fixture = TestBed.createComponent(AccountPageComponent);
  fixture.detectChanges();
  return {
    fixture,
    c: fixture.componentInstance,
    http,
    navigate,
    params,
    confirm: TestBed.inject(ConfirmService),
    el: fixture.nativeElement as HTMLElement,
  };
}

describe('AccountPageComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('shows a skeleton, then the profile section with the five tabs', () => {
    const { fixture, http, el } = setup();
    expect(el.querySelector('[aria-busy=true]')).not.toBeNull();
    http.expectOne('/api/users/me').flush(profile());
    fixture.detectChanges();
    expect([...el.querySelectorAll('[role=tab]')].map((t) => t.textContent?.trim())).toEqual([
      'Profile',
      'Email',
      'Password',
      'Addresses',
      'Danger zone',
    ]);
    expect(el.querySelector('app-account-profile')).not.toBeNull();
    expect(el.querySelector('[role=tab][aria-selected=true]')?.textContent?.trim()).toBe('Profile');
  });

  it('opens the section named in the URL and ignores an unknown one', () => {
    const a = setup({ section: 'password' });
    a.http.expectOne('/api/users/me').flush(profile());
    a.fixture.detectChanges();
    expect(a.el.querySelector('app-account-password')).not.toBeNull();
    a.params.next(convertToParamMap({ section: 'nonsense' }));
    a.fixture.detectChanges();
    expect(a.el.querySelector('app-account-profile')).not.toBeNull();
  });

  it('shows a retry when the account cannot be loaded', () => {
    const { fixture, c, http, el } = setup();
    http.expectOne('/api/users/me').flush({ message: 'down' }, { status: 503, statusText: 'Unavailable' });
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')).not.toBeNull();
    c.load();
    http.expectOne('/api/users/me').flush(profile());
    fixture.detectChanges();
    expect(el.querySelector('app-account-profile')).not.toBeNull();
  });

  it('switches section through the URL', async () => {
    const { fixture, c, http, navigate } = setup();
    http.expectOne('/api/users/me').flush(profile());
    fixture.detectChanges();
    await c.select('email');
    expect(navigate).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: { section: 'email' } }));
  });

  it('asks before leaving a section with unsaved edits, and stays if the user keeps editing', async () => {
    const { fixture, c, http, navigate, confirm } = setup();
    http.expectOne('/api/users/me').flush(profile());
    fixture.detectChanges();
    c.dirty.set(true);
    queueMicrotask(() => confirm.answer(false));
    await c.select('password');
    expect(navigate).not.toHaveBeenCalled();
    expect(c.dirty()).toBe(true);

    queueMicrotask(() => confirm.answer(true));
    await c.select('password');
    expect(navigate).toHaveBeenCalled();
    expect(c.dirty()).toBe(false);
  });

  it('blocks the browser unload prompt only while there are unsaved edits', () => {
    const { fixture, c, http } = setup();
    http.expectOne('/api/users/me').flush(profile());
    fixture.detectChanges();
    const quiet = new Event('beforeunload', { cancelable: true }) as BeforeUnloadEvent;
    c.onBeforeUnload(quiet);
    expect(quiet.defaultPrevented).toBe(false);
    c.dirty.set(true);
    const busy = new Event('beforeunload', { cancelable: true }) as BeforeUnloadEvent;
    c.onBeforeUnload(busy);
    expect(busy.defaultPrevented).toBe(true);
  });

  it('passes a Google-only profile to the sections', () => {
    const { fixture, http, el } = setup({ section: 'email' });
    http.expectOne('/api/users/me').flush(googleOnly());
    fixture.detectChanges();
    expect(el.textContent).toContain('signs in with Google');
  });
});

describe('unsavedChangesGuard', () => {
  it('lets the user leave a clean page, and asks about a dirty one', async () => {
    TestBed.configureTestingModule({});
    const confirm = TestBed.inject(ConfirmService);
    const run = (dirty: boolean) =>
      TestBed.runInInjectionContext(() =>
        unsavedChangesGuard({ hasUnsavedChanges: () => dirty } as never, {} as never, {} as never, {} as never),
      );
    expect(run(false)).toBe(true);
    const pending = run(true) as Promise<boolean>;
    confirm.answer(false);
    await expect(pending).resolves.toBe(false);
    const again = run(true) as Promise<boolean>;
    confirm.answer(true);
    await expect(again).resolves.toBe(true);
  });
});
