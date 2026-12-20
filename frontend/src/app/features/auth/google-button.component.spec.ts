import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { GoogleButtonComponent } from './google-button.component';
import { GoogleIdApi, GoogleIdentity } from './google-identity.service';

const result = { id: 1, name: 'Asha Rao', email: 'asha@example.com', token: 'a.b.c' };

function setup(loader: () => Promise<GoogleIdApi>) {
  TestBed.configureTestingModule({
    providers: [provideHttpClient(), provideHttpClientTesting(), { provide: GoogleIdentity, useValue: { load: loader } }],
  });
  const http = TestBed.inject(HttpTestingController);
  const fixture = TestBed.createComponent(GoogleButtonComponent);
  const authenticated = vi.fn();
  fixture.componentInstance.authenticated.subscribe(authenticated);
  fixture.detectChanges();
  const el = fixture.nativeElement as HTMLElement;
  return { fixture, c: fixture.componentInstance, http, el, authenticated };
}

const flushAsync = async (fixture: { detectChanges(): void; whenStable(): Promise<unknown> }) => {
  await Promise.resolve();
  await fixture.whenStable();
  await new Promise((resolve) => setTimeout(resolve));
  fixture.detectChanges();
};

describe('GoogleButtonComponent', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('shows nothing and never touches Google when Google sign-in is not configured', async () => {
    const load = vi.fn();
    const { fixture, http, el } = setup(load);
    http.expectOne('/api/auth/config').flush({ googleEnabled: false, googleClientId: '' });
    await flushAsync(fixture);
    expect(load).not.toHaveBeenCalled();
    expect(el.querySelector('.google')).toBeNull();
  });

  it('stays hidden, without an error, when the config cannot be fetched', async () => {
    const load = vi.fn();
    const { fixture, http, el } = setup(load);
    http.expectOne('/api/auth/config').flush({ message: 'down' }, { status: 503, statusText: 'Unavailable' });
    await flushAsync(fixture);
    expect(load).not.toHaveBeenCalled();
    expect(el.textContent?.trim()).toBe('');
  });

  it('asks Google to draw its own "Continue with Google" button for the configured client', async () => {
    const api: GoogleIdApi = { initialize: vi.fn(), renderButton: vi.fn() };
    const { fixture, http } = setup(() => Promise.resolve(api));
    http.expectOne('/api/auth/config').flush({ googleEnabled: true, googleClientId: 'my-client.apps.googleusercontent.com' });
    await flushAsync(fixture);

    expect(api.initialize).toHaveBeenCalledWith(expect.objectContaining({
      client_id: 'my-client.apps.googleusercontent.com',
      ux_mode: 'popup',
      auto_select: false,
    }));
    expect(api.renderButton).toHaveBeenCalledWith(expect.any(HTMLElement), expect.objectContaining({
      text: 'continue_with',
      theme: 'outline',
      size: 'large',
    }));
  });

  it('sends the credential to our backend and reports the signed-in user', async () => {
    let callback: (r: { credential?: string }) => void = () => undefined;
    const api: GoogleIdApi = { initialize: vi.fn((cfg) => (callback = cfg.callback)), renderButton: vi.fn() };
    const { fixture, c, http, authenticated, el } = setup(() => Promise.resolve(api));
    http.expectOne('/api/auth/config').flush({ googleEnabled: true, googleClientId: 'id' });
    await flushAsync(fixture);

    callback({ credential: 'google.id.token' });
    expect(c.pending()).toBe(true);
    const request = http.expectOne('/api/auth/google');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ idToken: 'google.id.token' });
    expect(request.request.withCredentials).toBe(true); // so the refresh cookie is accepted
    request.flush(result);
    fixture.detectChanges();

    expect(authenticated).toHaveBeenCalledWith(result);
    expect(c.pending()).toBe(false);
    expect(el.querySelector('[role=alert]')).toBeNull();
  });

  it('shows the server\'s reason when our backend refuses the credential', async () => {
    let callback: (r: { credential?: string }) => void = () => undefined;
    const api: GoogleIdApi = { initialize: vi.fn((cfg) => (callback = cfg.callback)), renderButton: vi.fn() };
    const { fixture, http, authenticated, el } = setup(() => Promise.resolve(api));
    http.expectOne('/api/auth/config').flush({ googleEnabled: true, googleClientId: 'id' });
    await flushAsync(fixture);

    callback({ credential: 'bad' });
    http.expectOne('/api/auth/google').flush(
      { status: 403, code: 'FORBIDDEN', message: 'This account has been deactivated', fieldErrors: [] },
      { status: 403, statusText: 'Forbidden' },
    );
    fixture.detectChanges();
    expect(authenticated).not.toHaveBeenCalled();
    expect(el.querySelector('[role=alert]')?.textContent).toBeTruthy();
  });

  it('copes with Google handing back no credential (for example the popup was closed)', async () => {
    let callback: (r: { credential?: string }) => void = () => undefined;
    const api: GoogleIdApi = { initialize: vi.fn((cfg) => (callback = cfg.callback)), renderButton: vi.fn() };
    const { fixture, c, http } = setup(() => Promise.resolve(api));
    http.expectOne('/api/auth/config').flush({ googleEnabled: true, googleClientId: 'id' });
    await flushAsync(fixture);
    callback({});
    http.expectNone('/api/auth/google');
    expect(c.error()).toContain('try again');
    expect(c.pending()).toBe(false);
  });

  it('explains that email sign-in still works when Google\'s script is blocked', async () => {
    const { fixture, http, el } = setup(() => Promise.reject(new Error('blocked')));
    http.expectOne('/api/auth/config').flush({ googleEnabled: true, googleClientId: 'id' });
    await flushAsync(fixture);
    expect(el.textContent).toContain('unavailable right now');
    expect(el.textContent).toContain('email');
  });
});
