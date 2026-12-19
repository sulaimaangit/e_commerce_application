import { ChangeDetectionStrategy, Component } from '@angular/core';

@Component({
  selector: 'app-edit-profile-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container panel">
    <span class="eyebrow">Your account</span>
    <h1>Edit profile</h1>
    <p>// TODO(phase-2): auth-service has no profile update endpoint.</p>
  </section>`,
  styles: [
    `
      .panel {
        padding-block: 4rem;
      }
      .panel h1 {
        letter-spacing: -0.05em;
      }
      .panel p {
        color: var(--muted);
        line-height: 1.7;
      }
    `,
  ],
})
export class EditProfilePageComponent {}
