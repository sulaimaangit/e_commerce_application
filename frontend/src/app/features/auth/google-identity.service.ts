import { Injectable } from '@angular/core';

/** The slice of Google Identity Services this app uses. */
export interface GoogleIdApi {
  initialize(config: {
    client_id: string;
    callback: (response: { credential?: string }) => void;
    ux_mode?: 'popup' | 'redirect';
    auto_select?: boolean;
    cancel_on_tap_outside?: boolean;
  }): void;
  renderButton(host: HTMLElement, options: Record<string, unknown>): void;
}
declare global {
  interface Window {
    google?: { accounts?: { id?: GoogleIdApi } };
  }
}

const SCRIPT_SRC = 'https://accounts.google.com/gsi/client';

/** Loads Google's script on demand (only the auth pages ask for it) and hands out its API. */
@Injectable({ providedIn: 'root' })
export class GoogleIdentity {
  private loading: Promise<GoogleIdApi> | null = null;

  load(timeoutMs = 10_000): Promise<GoogleIdApi> {
    const existing = window.google?.accounts?.id;
    if (existing) return Promise.resolve(existing);
    this.loading ??= new Promise<GoogleIdApi>((resolve, reject) => {
      const fail = () => {
        this.loading = null; // allow a later retry
        reject(new Error('Google sign-in could not be loaded.'));
      };
      const script = document.createElement('script');
      script.src = SCRIPT_SRC;
      script.async = true;
      script.defer = true;
      const timer = setTimeout(() => {
        script.remove();
        fail();
      }, timeoutMs);
      script.onload = () => {
        clearTimeout(timer);
        const api = window.google?.accounts?.id;
        if (api) resolve(api);
        else fail();
      };
      script.onerror = () => {
        clearTimeout(timer);
        script.remove();
        fail();
      };
      document.head.appendChild(script);
    });
    return this.loading;
  }
}
