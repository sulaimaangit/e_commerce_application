import { TestBed } from '@angular/core/testing';
import { GoogleIdentity } from './google-identity.service';

describe('GoogleIdentity', () => {
  let appended: HTMLScriptElement[];

  beforeEach(() => {
    appended = [];
    delete window.google;
    vi.spyOn(document.head, 'appendChild').mockImplementation((node) => {
      appended.push(node as HTMLScriptElement);
      return node;
    });
  });
  afterEach(() => {
    vi.restoreAllMocks();
    delete window.google;
  });

  it('adds Google\'s script only when asked, and only once', async () => {
    const service = TestBed.inject(GoogleIdentity);
    expect(appended).toHaveLength(0);

    const first = service.load();
    const second = service.load();
    expect(appended).toHaveLength(1);
    expect(appended[0].src).toBe('https://accounts.google.com/gsi/client');
    expect(appended[0].async).toBe(true);

    const api = { initialize: vi.fn(), renderButton: vi.fn() };
    window.google = { accounts: { id: api } };
    appended[0].onload?.(new Event('load'));
    await expect(first).resolves.toBe(api);
    await expect(second).resolves.toBe(api);
  });

  it('does not load the script again when Google is already on the page', async () => {
    const api = { initialize: vi.fn(), renderButton: vi.fn() };
    window.google = { accounts: { id: api } };
    await expect(TestBed.inject(GoogleIdentity).load()).resolves.toBe(api);
    expect(appended).toHaveLength(0);
  });

  it('fails cleanly when the script is blocked, and can be retried afterwards', async () => {
    const service = TestBed.inject(GoogleIdentity);
    const attempt = service.load();
    appended[0].onerror?.(new Event('error'));
    await expect(attempt).rejects.toThrow('could not be loaded');

    const retry = service.load();
    expect(appended).toHaveLength(2);
    window.google = { accounts: { id: { initialize: vi.fn(), renderButton: vi.fn() } } };
    appended[1].onload?.(new Event('load'));
    await expect(retry).resolves.toBeTruthy();
  });

  it('gives up when the script never arrives', async () => {
    vi.useFakeTimers();
    const attempt = TestBed.inject(GoogleIdentity).load(5000);
    const assertion = expect(attempt).rejects.toThrow('could not be loaded');
    await vi.advanceTimersByTimeAsync(5001);
    await assertion;
    vi.useRealTimers();
  });
});
