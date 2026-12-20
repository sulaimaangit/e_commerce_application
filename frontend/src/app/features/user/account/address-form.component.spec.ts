import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { apiErrorInterceptor } from '../../../core/interceptors/error-handler.interceptor';
import { address, STATES } from '../testing/user-fixtures';
import { AddressFormComponent } from './address-form.component';

describe('AddressFormComponent', () => {
  function setup(existing: ReturnType<typeof address> | null = null) {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([apiErrorInterceptor])), provideHttpClientTesting()],
    });
    const fixture = TestBed.createComponent(AddressFormComponent);
    fixture.componentRef.setInput('states', STATES);
    fixture.componentRef.setInput('address', existing);
    const saved = vi.fn();
    const cancelled = vi.fn();
    fixture.componentInstance.saved.subscribe(saved);
    fixture.componentInstance.cancelled.subscribe(cancelled);
    fixture.detectChanges();
    const fill = () =>
      fixture.componentInstance.form.patchValue({
        label: 'Home',
        recipientName: 'Asha Rao',
        phone: '98765 43210',
        line1: '12 MG Road',
        city: 'Bengaluru',
        state: 'Karnataka',
        pincode: '560038',
      });
    return {
      fixture,
      c: fixture.componentInstance,
      http: TestBed.inject(HttpTestingController),
      saved,
      cancelled,
      fill,
      el: fixture.nativeElement as HTMLElement,
    };
  }
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('offers the states from the server list in a dropdown', () => {
    const { el } = setup();
    expect([...el.querySelectorAll('#ad-state option')].map((o) => o.textContent?.trim())).toEqual([
      'Select a state',
      ...STATES,
    ]);
  });

  it('rejects a PIN code that is short, non-numeric or starts with 0, and a missing state', () => {
    const { c, http, fill } = setup();
    fill();
    for (const pin of ['56003', '012345', '56003a', '5600388']) {
      c.form.patchValue({ pincode: pin });
      expect(c.form.controls.pincode.invalid).toBe(true);
    }
    c.form.patchValue({ pincode: '560038', state: '' });
    c.save();
    http.expectNone('/api/users/me/addresses');
    expect(c.form.controls.state.invalid).toBe(true);
    c.form.patchValue({ state: 'Karnataka' });
    expect(c.form.valid).toBe(true);
  });

  it('creates an address with trimmed values and nulls for empty optional lines', () => {
    const { c, http, saved, fill } = setup();
    fill();
    c.form.patchValue({ label: ' Home ', isDefault: true });
    c.save();
    const request = http.expectOne('/api/users/me/addresses');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      label: 'Home',
      recipientName: 'Asha Rao',
      phone: '98765 43210',
      line1: '12 MG Road',
      line2: null,
      landmark: null,
      city: 'Bengaluru',
      state: 'Karnataka',
      pincode: '560038',
      isDefault: true,
    });
    request.flush(address(4, 'Home', true));
    expect(saved).toHaveBeenCalledWith(expect.objectContaining({ id: 4 }));
  });

  it('edits an existing address with PUT, pre-filled', () => {
    const { c, http, saved } = setup(address(7, 'Office'));
    expect(c.form.controls.label.value).toBe('Office');
    expect(c.form.controls.pincode.value).toBe('560038');
    c.form.patchValue({ city: 'Mysuru' });
    c.save();
    const request = http.expectOne('/api/users/me/addresses/7');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body.city).toBe('Mysuru');
    request.flush(address(7, 'Office'));
    expect(saved).toHaveBeenCalled();
  });

  it("shows the server's limit message and lets the user retry after a field error", () => {
    const { fixture, c, http, fill, el } = setup();
    fill();
    c.save();
    http.expectOne('/api/users/me/addresses').flush(
      {
        status: 400,
        code: 'VALIDATION_FAILED',
        message: 'bad',
        fieldErrors: [{ field: 'pincode', message: 'Enter a valid 6-digit PIN code' }],
      },
      { status: 400, statusText: 'Bad Request' },
    );
    fixture.detectChanges();
    expect(el.textContent).toContain('valid 6-digit PIN code');
    c.save(); // the stale server error must not block a retry
    http.expectOne('/api/users/me/addresses').flush(
      { status: 409, code: 'CONFLICT', message: 'You can save up to 10 addresses', fieldErrors: [] },
      { status: 409, statusText: 'Conflict' },
    );
    fixture.detectChanges();
    expect(c.error()).toContain('up to 10 addresses');
  });

  it('can be cancelled', () => {
    const { el, cancelled } = setup();
    [...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Cancel'))!.click();
    expect(cancelled).toHaveBeenCalled();
  });
});
