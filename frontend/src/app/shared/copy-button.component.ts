import { ChangeDetectionStrategy, Component, input, signal } from '@angular/core';

/** A small "copy" control for ids and references; announces the result for screen readers. */
@Component({
  selector: 'app-copy-button',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button type="button" class="copy" (click)="copy()" [attr.aria-label]="'Copy ' + (label() || value())">
      {{ state() === 'copied' ? '✓ Copied' : state() === 'failed' ? 'Copy failed' : 'Copy' }}
    </button>
    <span class="sr-only" role="status">{{ state() === 'copied' ? (label() || 'Value') + ' copied' : '' }}</span>
  `,
  styles: `
    .copy {
      font: inherit;
      font-size: 0.72rem;
      font-weight: 700;
      color: var(--brand);
      background: none;
      border: 1px solid var(--line);
      border-radius: 999px;
      padding: 0.1rem 0.55rem;
      cursor: pointer;
      white-space: nowrap;
    }
    .copy:hover {
      background: var(--paper);
    }
    .sr-only {
      position: absolute;
      width: 1px;
      height: 1px;
      overflow: hidden;
      clip: rect(0, 0, 0, 0);
    }
  `,
})
export class CopyButtonComponent {
  readonly value = input.required<string>();
  /** What is being copied, used in the accessible name ("order number"). */
  readonly label = input('');
  readonly state = signal<'idle' | 'copied' | 'failed'>('idle');

  async copy(): Promise<void> {
    try {
      await navigator.clipboard.writeText(this.value());
      this.state.set('copied');
    } catch {
      this.state.set('failed');
    }
    setTimeout(() => this.state.set('idle'), 1800);
  }
}
