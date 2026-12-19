import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { AuthService } from '../auth/auth.service';

@Component({
  selector: 'app-profile-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container panel">
    <span class="eyebrow">Your account</span>
    <h1>Your profile</h1>
    @if (loading()) {
      <p>Loading your details…</p>
    } @else if (error()) {
      <p class="error-text">{{ error() }}</p>
    } @else if (profile(); as user) {
      <dl>
        <div>
          <dt>Name</dt>
          <dd>{{ user.name }}</dd>
        </div>
        <div>
          <dt>Email</dt>
          <dd>{{ user.email }}</dd>
        </div>
      </dl>
      <p class="hint">
        // TODO(phase-2): profile editing and address endpoints are not implemented.
      </p>
    }
  </section>`,
  styles: [
    `
      .panel {
        padding-block: 4rem;
        max-width: 48rem;
      }
      .panel h1 {
        letter-spacing: -0.05em;
      }
      .panel p {
        color: var(--muted);
        line-height: 1.7;
      }
      dl {
        background: white;
        border: 1px solid var(--line);
        border-radius: var(--radius);
        padding: 1rem;
      }
      dl div {
        display: flex;
        justify-content: space-between;
        padding: 0.75rem 0;
        border-bottom: 1px solid var(--line);
      }
      dl div:last-child {
        border: 0;
      }
      dt {
        color: var(--muted);
      }
      dd {
        margin: 0;
        font-weight: 700;
      }
      .hint {
        font-size: 0.84rem;
      }
    `,
  ],
})
export class ProfilePageComponent implements OnInit {
  private readonly service = inject(AuthService);
  readonly profile = signal<{ name: string; email: string } | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  ngOnInit() {
    this.service.me().subscribe({
      next: (u) => {
        this.profile.set(u);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(e.message);
        this.loading.set(false);
      },
    });
  }
}
