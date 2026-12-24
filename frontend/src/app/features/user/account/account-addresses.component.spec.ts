import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { apiErrorInterceptor } from '../../../core/interceptors/error-handler.interceptor';
import { ConfirmService } from '../../../core/services/confirm.service';
import { ToastService } from '../../../core/services/toast.service';
import { address, STATES } from '../testing/user-fixtures';
import { AccountAddressesComponent } from './account-addresses.component';

describe('AccountAddressesComponent', () => {
  function setup(list = [address(1, 'Home', true), address(2, 'Office')]) {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([apiErrorInterceptor])), provideHttpClientTesting()],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AccountAddressesComponent);
    fixture.detectChanges();
    http.expectOne('/api/users/me/addresses').flush(list);
    http.expectOne('/api/users/states').flush(STATES);
    fixture.detectChanges();
    return { fixture, c: fixture.componentInstance, http, el: fixture.nativeElement as HTMLElement };
  }
  const click = (el: HTMLElement, label: string) =>
    [...el.querySelectorAll('button')]
      .find((b) => b.getAttribute('aria-label') === label || b.textContent?.trim() === label)!
      .click();
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('lists addresses, marks the default and only offers "make default" on the others', () => {
    const { el } = setup();
    expect(el.querySelectorAll('li').length).toBe(2);
    expect(el.querySelector('li.default')?.textContent).toContain('Default');
    expect(el.querySelector('[aria-label="Make Home the default"]')).toBeNull();
    expect(el.querySelector('[aria-label="Make Office the default"]')).not.toBeNull();
  });

  it('shows an empty state', () => {
    const { el } = setup([]);
    expect(el.textContent).toContain("haven't saved an address yet");
  });

  it('shows a loading skeleton first, and a retry when loading fails', () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([apiErrorInterceptor])), provideHttpClientTesting()],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AccountAddressesComponent);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[aria-busy=true]')).not.toBeNull();
    http.expectOne('/api/users/me/addresses').flush({ message: 'down' }, { status: 503, statusText: 'Unavailable' });
    http.match('/api/users/states').forEach((r) => r.flush(STATES));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role=alert]')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Try again');
    http.verify();
  });

  it('makes another address the default and refreshes the list', () => {
    const { fixture, http, el } = setup();
    click(el, 'Make Office the default');
    const request = http.expectOne('/api/users/me/addresses/2/default');
    expect(request.request.method).toBe('POST');
    request.flush(address(2, 'Office', true));
    http.expectOne('/api/users/me/addresses').flush([address(1, 'Home'), address(2, 'Office', true)]);
    fixture.detectChanges();
    expect(el.querySelector('li.default')?.textContent).toContain('Office');
  });

  it('deletes only after confirmation', async () => {
    const { fixture, http, el } = setup();
    const confirm = TestBed.inject(ConfirmService);
    click(el, 'Delete Office');
    confirm.answer(false);
    await fixture.whenStable();
    http.expectNone('/api/users/me/addresses/2');

    click(el, 'Delete Office');
    confirm.answer(true);
    await fixture.whenStable();
    http.expectOne('/api/users/me/addresses/2').flush(null, { status: 204, statusText: 'No Content' });
    http.expectOne('/api/users/me/addresses').flush([address(1, 'Home', true)]);
    fixture.detectChanges();
    expect(el.querySelectorAll('li').length).toBe(1);
    expect(TestBed.inject(ToastService).message()).toBe('Address deleted.');
  });

  it('opens the form to add, and closes it on cancel', () => {
    const { fixture, el } = setup();
    click(el, 'Add an address');
    fixture.detectChanges();
    expect(el.querySelector('app-address-form')).not.toBeNull();
    click(el, 'Cancel');
    fixture.detectChanges();
    expect(el.querySelector('app-address-form')).toBeNull();
  });

  it('disables "Add an address" at the limit of 10', () => {
    const ten = Array.from({ length: 10 }, (_, i) => address(i + 1, `A${i + 1}`, i === 0));
    const { el } = setup(ten);
    expect(el.textContent).toContain('maximum of 10 addresses');
    expect([...el.querySelectorAll('button')].find((b) => b.textContent?.trim() === 'Add an address')!.disabled).toBe(true);
  });
});
