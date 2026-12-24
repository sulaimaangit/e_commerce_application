import { ChangeDetectionStrategy, Component, input } from '@angular/core';

let nextLogoId = 0;

/** The RigForge mark (a chip with a forge spark) and wordmark. Same drawing as public/favicon.svg. */
@Component({
  selector: 'app-logo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg class="mark" viewBox="0 0 64 64" aria-hidden="true" [style.width.px]="size()" [style.height.px]="size()">
      <defs>
        <linearGradient [attr.id]="gradId" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stop-color="#4f46e5" /><stop offset="1" stop-color="#7c3aed" />
        </linearGradient>
      </defs>
      <rect width="64" height="64" rx="15" [attr.fill]="'url(#' + gradId + ')'" />
      <path
        d="M24 9v6M32 9v6M40 9v6M24 49v6M32 49v6M40 49v6M9 24h6M9 32h6M9 40h6M49 24h6M49 32h6M49 40h6"
        stroke="#eef0ff"
        stroke-width="3.2"
        stroke-linecap="round"
      />
      <rect x="15" y="15" width="34" height="34" rx="6" fill="#eef0ff" />
      <path d="M35.5 19.5 25 34.2h6.6L28.4 44.5 39 29.8h-6.6z" fill="#f97316" />
    </svg>
    <span class="word">Rig<span class="forge">Forge</span></span>
  `,
  styles: `
    :host { display: inline-flex; align-items: center; gap: 0.55rem; }
    .mark { flex: none; display: block; }
    .word { font-weight: 850; letter-spacing: -0.045em; font-size: 1.2rem; line-height: 1; }
    .forge { color: var(--accent-ink); }
    :host(.on-dark) .word { color: #fff; }
    :host(.on-dark) .forge { color: var(--accent); }
  `,
})
export class LogoComponent {
  readonly size = input(32);
  /** Unique per instance: the header and footer both draw the logo, and SVG gradient ids are document-wide. */
  protected readonly gradId = `rf-logo-${nextLogoId++}`;
}
