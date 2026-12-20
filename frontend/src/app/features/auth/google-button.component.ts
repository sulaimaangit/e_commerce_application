import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  OnInit,
  effect,
  inject,
  output,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { environment } from '../../../environments/environment';
import { apiErrorMessage } from '../../core/forms/api-field-errors';
import { AuthResult } from './auth.models';
import { AuthService } from './auth.service';
import { GoogleIdentity } from './google-identity.service';

/**
 * "Continue with Google". Google renders the button itself (so it follows their branding rules); we only hand
 * its credential to our own backend, which verifies it and issues our normal session.
 */
@Component({
  selector: 'app-google-button',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (enabled()) {
      <div class="google" [class.busy]="pending()">
        <div #host class="host" aria-live="polite"></div>
        @if (pending()) { <p class="note" role="status">Signing you in with Google…</p> }
        @if (error()) { <p class="error-text" role="alert">{{ error() }}</p> }
      </div>
    }
  `,
  styles: `
    .google { display: grid; justify-items: center; gap: 0.4rem; }
    .host { min-height: 44px; width: 100%; display: flex; justify-content: center; }
    .busy .host { opacity: 0.5; pointer-events: none; }
    .note { margin: 0; color: var(--muted); font-size: 0.85rem; }
    .error-text { margin: 0; text-align: center; }
  `,
})
export class GoogleButtonComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly google = inject(GoogleIdentity);
  private readonly host = viewChild<ElementRef<HTMLElement>>('host');

  /** A Google credential was accepted by our backend. */
  readonly authenticated = output<AuthResult>();

  readonly enabled = signal(false);
  readonly pending = signal(false);
  readonly error = signal('');
  private clientId = '';

  constructor() {
    // The container only exists once Google sign-in is enabled and the view has rendered, so wait for it.
    effect(() => {
      const host = this.host();
      if (host && this.enabled()) untracked(() => this.render(host.nativeElement));
    });
  }

  ngOnInit(): void {
    if (environment.googleClientId) {
      this.start(environment.googleClientId);
      return;
    }
    this.auth.config().subscribe({
      next: (config) => {
        if (config.googleEnabled && config.googleClientId) this.start(config.googleClientId);
      },
      error: () => undefined, // no config means no Google button; password sign-in is unaffected
    });
  }

  private start(clientId: string): void {
    this.clientId = clientId;
    this.enabled.set(true);
  }

  private render(element: HTMLElement): void {
    if (!this.clientId || element.childElementCount > 0) return;
    this.google
      .load()
      .then((api) => {
        api.initialize({
          client_id: this.clientId,
          ux_mode: 'popup',
          auto_select: false,
          cancel_on_tap_outside: true,
          callback: (response) => this.onCredential(response.credential),
        });
        api.renderButton(element, {
          type: 'standard',
          theme: 'outline',
          size: 'large',
          text: 'continue_with',
          shape: 'pill',
          logo_alignment: 'left',
          width: Math.min(Math.max(element.clientWidth || 320, 200), 400),
        });
      })
      .catch(() => this.error.set('Google sign-in is unavailable right now. You can still sign in with your email.'));
  }

  private onCredential(credential: string | undefined): void {
    if (!credential) {
      this.error.set('Google did not return a sign-in. Please try again.');
      return;
    }
    this.error.set('');
    this.pending.set(true);
    this.auth.google(credential).subscribe({
      next: (result) => {
        this.pending.set(false);
        this.authenticated.emit(result);
      },
      error: (e) => {
        this.pending.set(false);
        this.error.set(apiErrorMessage(e, 'We could not sign you in with Google.'));
      },
    });
  }
}
