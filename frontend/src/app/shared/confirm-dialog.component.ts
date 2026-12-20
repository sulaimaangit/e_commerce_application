import { ChangeDetectionStrategy, Component, ElementRef, effect, inject, viewChild } from '@angular/core';
import { ConfirmService } from '../core/services/confirm.service';

@Component({
  selector: 'app-confirm-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (confirm.request(); as options) {
      <div class="backdrop" (click)="confirm.answer(false)" aria-hidden="true"></div>
      <div class="dialog surface" role="alertdialog" aria-modal="true" aria-labelledby="confirm-title"
        aria-describedby="confirm-message" (keydown.escape)="confirm.answer(false)">
        <h2 id="confirm-title">{{ options.title }}</h2>
        <p id="confirm-message">{{ options.message }}</p>
        <div class="buttons">
          <button #cancel class="button button-secondary" type="button" (click)="confirm.answer(false)">
            {{ options.cancelLabel ?? 'Cancel' }}
          </button>
          <button class="button" [class.danger]="options.danger" type="button" (click)="confirm.answer(true)">
            {{ options.confirmLabel ?? 'Confirm' }}
          </button>
        </div>
      </div>
    }
  `,
  styles: `
    .backdrop { position: fixed; inset: 0; background: rgba(0, 0, 0, 0.45); z-index: 80; }
    .dialog { position: fixed; z-index: 81; top: 22vh; left: 50%; transform: translateX(-50%);
      width: min(26rem, calc(100vw - 2rem)); padding: 1.3rem; }
    h2 { margin: 0 0 0.5rem; font-size: 1.2rem; }
    p { margin: 0 0 1rem; color: var(--muted); line-height: 1.5; }
    .buttons { display: flex; justify-content: flex-end; gap: 0.6rem; }
    .danger { background: var(--danger); }
  `,
})
export class ConfirmDialogComponent {
  readonly confirm = inject(ConfirmService);
  private readonly cancel = viewChild<ElementRef<HTMLButtonElement>>('cancel');

  constructor() {
    // Start on the safe choice so Enter/Space cannot confirm by accident.
    effect(() => this.cancel()?.nativeElement.focus());
  }
}
