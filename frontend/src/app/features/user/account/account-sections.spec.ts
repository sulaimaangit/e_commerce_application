import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { apiErrorInterceptor } from '../../../core/interceptors/error-handler.interceptor';
import { AuthState } from '../../../core/services/auth-state.service';
import { ConfirmService } from '../../../core/services/confirm.service';
import { ToastService } from '../../../core/services/toast.service';
import { googleOnly, profile } from '../testing/user-fixtures';
import { AccountDangerComponent } from './account-danger.component';
import { AccountEmailComponent } from './account-email.component';
import { AccountPasswordComponent } from './account-password.component';
import { AccountProfileComponent } from './account-profile.component';

const apiError = (status: number, message: string, fieldErrors: { field: string; message: string }[] = []) => [
  { status, code: status === 409 ? 'CONFLICT' : 'VALIDATION_FAILED', message, fieldErrors },
  { status, statusText: 'Error' },
] as const;

function configure() {
  TestBed.configureTestingModule({
    providers: [provideHttpClient(withInterceptors([apiErrorInterceptor])), provideHttpClientTesting(), provideRouter([])],
  });
  TestBed.inject(AuthState).setSession({ id: 5, name: 'Asha Rao', email: 'asha@example.com', token: 'h.eyJyb2xlIjoiUk9MRV9VU0VSIn0.s' });
  return TestBed.inject(HttpTestingController);
}
const text = (el: HTMLElement) => el.textContent?.replace(/\s+/g, ' ') ?? '';

describe('AccountProfileComponent', () => {
  function setup(p = profile()) {
    const http = configure();
    const fixture = TestBed.createComponent(AccountProfileComponent);
    fixture.componentRef.setInput('profile', p);
    const saved = vi.fn();
    const dirty = vi.fn();
    fixture.componentInstance.saved.subscribe(saved);
    fixture.componentInstance.dirtyChange.subscribe(dirty);
    fixture.detectChanges();
    return { fixture, c: fixture.componentInstance, http, saved, dirty, el: fixture.nativeElement as HTMLElement };
  }
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('shows the current values, and email and role are not editable', () => {
    const { c, el } = setup();
    expect(c.form.getRawValue()).toEqual({ name: 'Asha Rao', phone: '+919876543210', avatarUrl: '' });
    expect(Object.keys(c.form.controls)).toEqual(['name', 'phone', 'avatarUrl']);
    expect(text(el)).toContain('asha@example.com');
    expect(el.querySelector('button[type=submit]')?.hasAttribute('disabled')).toBe(true); // nothing to save yet
  });

  it('saves the edit with the loaded version, updates the header name and reports it as saved', () => {
    const { fixture, c, http, saved, dirty } = setup();
    c.form.patchValue({ name: '  Asha R. Rao ', phone: '98765 43210' });
    c.form.markAsDirty();
    c.form.updateValueAndValidity();
    expect(dirty).toHaveBeenLastCalledWith(true);
    c.save();

    const request = http.expectOne('/api/users/me');
    expect(request.request.method).toBe('PATCH');
    expect(request.request.body).toEqual({ name: 'Asha R. Rao', phone: '98765 43210', avatarUrl: null, version: 3 });
    const updated = profile({ name: 'Asha R. Rao', version: 4 });
    request.flush(updated);
    fixture.detectChanges();

    expect(saved).toHaveBeenCalledWith(updated);
    expect(TestBed.inject(AuthState).user()?.name).toBe('Asha R. Rao'); // visible in the header immediately
    expect(TestBed.inject(ToastService).message()).toBe('Profile saved.');
  });

  it('clears an emptied phone and avatar', () => {
    const { c, http } = setup(profile({ avatarUrl: 'https://img.example/a.png' }));
    c.form.patchValue({ phone: '', avatarUrl: '' });
    c.form.markAsDirty();
    c.save();
    expect(http.expectOne('/api/users/me').request.body).toMatchObject({ phone: null, avatarUrl: null });
  });

  it('maps server field errors onto the fields, and shows other failures at the top', () => {
    const { fixture, c, http, el } = setup();
    c.form.patchValue({ phone: '12345' });
    c.form.markAsDirty();
    c.save();
    http.expectOne('/api/users/me').flush(...apiError(400, 'Validation failed', [{ field: 'phone', message: 'Enter a 10-digit Indian mobile number starting with 6, 7, 8 or 9' }]));
    fixture.detectChanges();
    expect(text(el)).toContain('starting with 6, 7, 8 or 9');
    expect(c.error()).toBe('');

    c.save();
    http.expectOne('/api/users/me').flush(...apiError(409, 'Your profile was changed elsewhere. Reload it and try again.'));
    fixture.detectChanges();
    expect(c.error()).toContain('changed elsewhere');
    expect(c.pending()).toBe(false);
  });

  it('refuses obviously invalid input before calling the server', () => {
    const { c, http } = setup();
    c.form.patchValue({ name: 'A', avatarUrl: 'http://insecure.example/a.png' });
    c.save();
    http.expectNone('/api/users/me');
    expect(c.form.controls.name.invalid).toBe(true);
    expect(c.form.controls.avatarUrl.invalid).toBe(true);
  });

  it('can discard edits', () => {
    const { c, dirty } = setup();
    c.form.patchValue({ name: 'Changed' });
    c.form.markAsDirty();
    c.reset();
    expect(c.form.controls.name.value).toBe('Asha Rao');
    expect(dirty).toHaveBeenLastCalledWith(false);
  });
});

describe('AccountEmailComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  function setup(p = profile()) {
    const http = configure();
    const fixture = TestBed.createComponent(AccountEmailComponent);
    fixture.componentRef.setInput('profile', p);
    const changed = vi.fn();
    fixture.componentInstance.changed.subscribe(changed);
    fixture.detectChanges();
    return { fixture, c: fixture.componentInstance, http, changed, el: fixture.nativeElement as HTMLElement };
  }

  it('asks for a confirmation link on the new address and leaves the session and email alone', () => {
    const { fixture, c, http, el } = setup();
    c.form.setValue({ newEmail: '  New@Example.com ', currentPassword: 'StrongPass123' });
    c.form.markAsDirty();
    c.save();
    const request = http.expectOne('/api/users/me/email');
    expect(request.request.body).toEqual({ newEmail: 'new@example.com', currentPassword: 'StrongPass123' }); // normalised
    request.flush({ message: 'We sent a link' }, { status: 202, statusText: 'Accepted' });
    fixture.detectChanges();

    // nothing changes until the link is clicked: same token, same email, and the user is told where to look
    expect(TestBed.inject(AuthState).user()?.email).toBe('asha@example.com');
    expect(TestBed.inject(AuthState).token()).toBe('h.eyJyb2xlIjoiUk9MRV9VU0VSIn0.s');
    expect(text(el)).toContain('We sent a confirmation link to new@example.com');
    expect(text(el)).toContain('stays asha@example.com until you click it');
    expect(TestBed.inject(ToastService).message()).toContain('Confirmation link sent');
    expect(c.form.getRawValue()).toEqual({ newEmail: '', currentPassword: '' });
  });

  it('shows a wrong password, a taken address and a disposable one against their own fields', () => {
    const { fixture, c, http, el } = setup();
    c.form.setValue({ newEmail: 'taken@example.com', currentPassword: 'WrongPass999' });
    c.save();
    http.expectOne('/api/users/me/email').flush(...apiError(400, 'Password is incorrect', [{ field: 'currentPassword', message: 'Password is incorrect' }]));
    fixture.detectChanges();
    expect(text(el)).toContain('Password is incorrect');
    c.save();
    http.expectOne('/api/users/me/email').flush(...apiError(409, 'An account with this email already exists', [{ field: 'newEmail', message: 'An account with this email already exists' }]));
    fixture.detectChanges();
    expect(text(el)).toContain('already exists');
    c.save();
    http.expectOne('/api/users/me/email').flush(...apiError(400, 'x', [{ field: 'newEmail', message: "Please use a permanent email address. Disposable email services aren't accepted" }]));
    fixture.detectChanges();
    expect(text(el)).toContain('permanent email address');
    expect(TestBed.inject(AuthState).user()?.email).toBe('asha@example.com');
  });

  it('refuses a malformed or overlong address before calling the server', () => {
    const { c, http } = setup();
    for (const bad of ['not-an-email', 'a@b', `${'a'.repeat(250)}@example.com`]) {
      c.form.setValue({ newEmail: bad, currentPassword: 'StrongPass123' });
      c.save();
    }
    http.expectNone('/api/users/me/email');
    expect(c.newEmailError()).toContain('254');
  });

  it('is hidden for Google-only accounts, with an explanation', () => {
    const { el } = setup(googleOnly());
    expect(el.querySelector('form')).toBeNull();
    expect(text(el)).toContain('signs in with Google');
  });

  it('warns that old orders stay with the old address, and that the user will be signed out', () => {
    const { el } = setup();
    expect(text(el)).toContain('already placed stay linked');
    expect(text(el)).toContain('signed out everywhere');
  });

  it('shows whether the current address is verified, with a resend for an unverified one', () => {
    const verified = setup();
    expect(text(verified.el)).toContain('Verified');
    expect(text(verified.el)).not.toContain('Resend verification email');
    TestBed.resetTestingModule();

    const { fixture, http, el } = setup(profile({ emailVerified: false }));
    expect(text(el)).toContain('Not verified');
    const resend = [...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Resend verification email'))!;
    resend.click();
    http.expectOne('/api/auth/resend-verification').flush({ alreadyVerified: false, cooldownSeconds: 60 });
    fixture.detectChanges();
    expect(text(el)).toContain('Resend in 60s');
  });
});

describe('AccountPasswordComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  function setup(p = profile()) {
    const http = configure();
    const fixture = TestBed.createComponent(AccountPasswordComponent);
    fixture.componentRef.setInput('profile', p);
    const changed = vi.fn();
    fixture.componentInstance.changed.subscribe(changed);
    fixture.detectChanges();
    return { fixture, c: fixture.componentInstance, http, changed, el: fixture.nativeElement as HTMLElement };
  }

  it('needs the current password, a policy-compliant new one and a matching confirmation', () => {
    const { c, http } = setup();
    c.form.setValue({ currentPassword: '', newPassword: 'NewPass123', confirm: 'NewPass123' });
    c.form.markAsDirty();
    c.save();
    http.expectNone('/api/users/me/password');
    for (const bad of ['short1', 'nodigitshere', '12345678', 'x'.repeat(73) + '1']) {
      c.form.setValue({ currentPassword: 'StrongPass123', newPassword: bad, confirm: bad });
      c.save();
    }
    c.form.setValue({ currentPassword: 'StrongPass123', newPassword: 'NewPass123', confirm: 'Different123' });
    c.save();
    http.expectNone('/api/users/me/password');
  });

  it('changes the password and tells the user their other devices are signed out', () => {
    const { fixture, c, http, changed, el } = setup();
    expect(text(el)).toContain('other devices will be signed out');
    c.form.setValue({ currentPassword: 'StrongPass123', newPassword: 'NewPass123', confirm: 'NewPass123' });
    c.form.markAsDirty();
    c.save();
    const request = http.expectOne('/api/users/me/password');
    expect(request.request.body).toEqual({ currentPassword: 'StrongPass123', newPassword: 'NewPass123' });
    request.flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();
    expect(changed).toHaveBeenCalled();
    expect(TestBed.inject(ToastService).message()).toBe('Password changed.');
    expect(c.form.getRawValue()).toEqual({ currentPassword: '', newPassword: '', confirm: '' });
  });

  it('lets a Google-only user set a first password without a current one', () => {
    const { fixture, c, http, el } = setup(googleOnly());
    expect(el.querySelector('#pw-current')).toBeNull();
    expect(text(el)).toContain("don't have a password yet");
    expect(text(el)).toContain('Set password');
    c.form.setValue({ currentPassword: '', newPassword: 'FirstPass123', confirm: 'FirstPass123' });
    c.form.markAsDirty();
    c.save();
    const request = http.expectOne('/api/users/me/password');
    expect(request.request.body.currentPassword).toBeUndefined();
    expect(request.request.body.newPassword).toBe('FirstPass123');
    request.flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();
    expect(TestBed.inject(ToastService).message()).toBe('Password set.');
  });

  it('shows the server\'s verdict on a wrong current password or a reused one', () => {
    const { fixture, c, http, el } = setup();
    c.form.setValue({ currentPassword: 'WrongPass999', newPassword: 'NewPass123', confirm: 'NewPass123' });
    c.save();
    http.expectOne('/api/users/me/password').flush(...apiError(400, 'Password is incorrect', [{ field: 'currentPassword', message: 'Password is incorrect' }]));
    fixture.detectChanges();
    expect(text(el)).toContain('Password is incorrect');
    c.save();
    http.expectOne('/api/users/me/password').flush(...apiError(400, 'x', [{ field: 'newPassword', message: 'Choose a password different from your current one' }]));
    fixture.detectChanges();
    expect(text(el)).toContain('different from your current one');
  });
});

describe('AccountDangerComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  function setup(p = profile()) {
    const http = configure();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const fixture = TestBed.createComponent(AccountDangerComponent);
    fixture.componentRef.setInput('profile', p);
    fixture.detectChanges();
    return { fixture, c: fixture.componentInstance, http, navigate, confirm: TestBed.inject(ConfirmService), el: fixture.nativeElement as HTMLElement };
  }
  const answerNext = (confirm: ConfirmService, yes: boolean) => queueMicrotask(() => confirm.answer(yes));

  it('asks for the password, then a confirmation, and only then deactivates and signs out', async () => {
    const { fixture, c, http, navigate, confirm, el } = setup();
    expect(c.ready()).toBe(false);
    expect(el.querySelector('button[type=submit]')?.hasAttribute('disabled')).toBe(true);
    c.form.patchValue({ password: 'StrongPass123' });
    expect(c.ready()).toBe(true);

    answerNext(confirm, true);
    await c.submit();
    const request = http.expectOne('/api/users/me');
    expect(request.request.method).toBe('DELETE');
    expect(request.request.body).toEqual({ password: 'StrongPass123' });
    request.flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();

    expect(TestBed.inject(AuthState).isAuthenticated()).toBe(false);
    expect(navigate).toHaveBeenCalledWith('/');
    expect(TestBed.inject(ToastService).message()).toContain('deactivated');
  });

  it('does nothing when the user changes their mind in the dialog', async () => {
    const { c, http, confirm } = setup();
    c.form.patchValue({ password: 'StrongPass123' });
    answerNext(confirm, false);
    await c.submit();
    http.expectNone('/api/users/me');
    expect(TestBed.inject(AuthState).isAuthenticated()).toBe(true);
  });

  it('asks a Google-only user to type their email instead of a password', async () => {
    const { c, http, confirm, el } = setup(googleOnly());
    expect(el.querySelector('#da-pw')).toBeNull();
    expect(text(el)).toContain('Type your email address');
    c.form.patchValue({ confirmEmail: ' asha@example.com ' });
    answerNext(confirm, true);
    await c.submit();
    const request = http.expectOne('/api/users/me');
    expect(request.request.body).toEqual({ confirmEmail: 'asha@example.com' });
    request.flush(null, { status: 204, statusText: 'No Content' });
  });

  it('shows why a deactivation was refused and keeps the user signed in', async () => {
    const { fixture, c, http, confirm, el } = setup();
    c.form.patchValue({ password: 'WrongPass999' });
    answerNext(confirm, true);
    await c.submit();
    http.expectOne('/api/users/me').flush(...apiError(400, 'Password is incorrect', [{ field: 'password', message: 'Password is incorrect' }]));
    fixture.detectChanges();
    expect(text(el)).toContain('Password is incorrect');
    expect(TestBed.inject(AuthState).isAuthenticated()).toBe(true);

    answerNext(confirm, true);
    await c.submit();
    http.expectOne('/api/users/me').flush({ status: 403, code: 'FORBIDDEN', message: 'You are the last active administrator and cannot deactivate yourself', fieldErrors: [] }, { status: 403, statusText: 'Forbidden' });
    fixture.detectChanges();
    expect(c.error()).toContain('last active administrator');
  });
});
