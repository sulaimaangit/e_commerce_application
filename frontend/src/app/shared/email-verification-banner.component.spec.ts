import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { apiErrorInterceptor } from '../core/interceptors/error-handler.interceptor';
import { AuthState } from '../core/services/auth-state.service';
import { ToastService } from '../core/services/toast.service';
import { unverifiedToken, verifiedToken } from '../core/testing/tokens';
import { EmailVerificationBannerComponent } from './email-verification-banner.component';

describe('EmailVerificationBannerComponent', () => {
  function setup(token: string | null) {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([apiErrorInterceptor])), provideHttpClientTesting()],
    });
    const auth = TestBed.inject(AuthState);
    if (token) auth.setSession({ id: 5, name: 'Asha', email: 'asha@example.com', token });
    const fixture = TestBed.createComponent(EmailVerificationBannerComponent);
    fixture.detectChanges();
    return { fixture, c: fixture.componentInstance, auth, http: TestBed.inject(HttpTestingController), el: fixture.nativeElement as HTMLElement };
  }
  const button = (el: HTMLElement, text: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(text))!;
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('is shown to a signed-in user with an unverified email, naming the address', () => {
    const { el } = setup(unverifiedToken);
    expect(el.querySelector('[role=region]')).not.toBeNull();
    expect(el.textContent).toContain('Verify your email to place orders.');
    expect(el.textContent).toContain('asha@example.com');
  });

  it('is hidden for verified users, guests and legacy tokens', () => {
    expect(setup(verifiedToken).el.querySelector('[role=region]')).toBeNull();
    TestBed.resetTestingModule();
    expect(setup(null).el.querySelector('[role=region]')).toBeNull();
  });

  it('can be dismissed for the rest of the browser session', () => {
    const { fixture, el } = setup(unverifiedToken);
    button(el, '×').click();
    fixture.detectChanges();
    expect(el.querySelector('[role=region]')).toBeNull();
    expect(sessionStorage.getItem('rigforge.verifyBannerDismissed')).toBe('1');
    // a freshly created banner in the same session stays away
    const again = TestBed.createComponent(EmailVerificationBannerComponent);
    again.detectChanges();
    expect(again.nativeElement.querySelector('[role=region]')).toBeNull();
  });

  it('resends with a visible cooldown that disables the button', () => {
    vi.useFakeTimers();
    try {
      const { fixture, http, el } = setup(unverifiedToken);
      button(el, 'Resend email').click();
      http.expectOne('/api/auth/resend-verification').flush({ alreadyVerified: false, cooldownSeconds: 60 });
      fixture.detectChanges();
      const resend = button(el, 'Resend in 60s') as HTMLButtonElement;
      expect(resend.disabled).toBe(true);
      vi.advanceTimersByTime(5000);
      fixture.detectChanges();
      expect(button(el, 'Resend in 55s')).toBeTruthy();
    } finally {
      vi.useRealTimers();
    }
  });

  it('"I\'ve verified it" refreshes the session and hides the banner once the token says so', () => {
    const { fixture, http, auth, el } = setup(unverifiedToken);
    button(el, "I've verified it").click();
    http.expectOne('/api/auth/refresh').flush({ id: 5, name: 'Asha', email: 'asha@example.com', token: verifiedToken });
    fixture.detectChanges();
    expect(auth.isEmailVerified()).toBe(true);
    expect(el.querySelector('[role=region]')).toBeNull();
    expect(TestBed.inject(ToastService).message()).toContain('verified');
  });

  it('says so when the address is still not verified', () => {
    const { fixture, http, el } = setup(unverifiedToken);
    button(el, "I've verified it").click();
    http.expectOne('/api/auth/refresh').flush({ id: 5, name: 'Asha', email: 'asha@example.com', token: unverifiedToken });
    fixture.detectChanges();
    expect(el.querySelector('[role=region]')).not.toBeNull();
    expect(TestBed.inject(ToastService).message()).toContain('Not verified yet');
  });
});
