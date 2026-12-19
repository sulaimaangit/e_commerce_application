import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
@Component({
  selector: 'app-quantity-input',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<div class="quantity">
    <button
      type="button"
      (click)="change(-1)"
      [disabled]="value() <= min()"
      aria-label="Decrease quantity"
    >
      −</button
    ><output>{{ value() }}</output
    ><button
      type="button"
      (click)="change(1)"
      [disabled]="value() >= max()"
      aria-label="Increase quantity"
    >
      +
    </button>
  </div>`,
  styles: [
    `
      .quantity {
        display: inline-flex;
        align-items: center;
        border: 1px solid var(--line);
        border-radius: 999px;
        background: white;
      }
      .quantity button {
        width: 2.5rem;
        height: 2.5rem;
        border: 0;
        background: transparent;
        font-size: 1.2rem;
        cursor: pointer;
      }
      .quantity output {
        min-width: 1.5rem;
        text-align: center;
        font-weight: 700;
      }
    `,
  ],
})
export class QuantityInputComponent {
  readonly value = input(1);
  readonly min = input(1);
  readonly max = input(100);
  readonly valueChange = output<number>();
  change(delta: number) {
    this.valueChange.emit(Math.max(this.min(), Math.min(this.max(), this.value() + delta)));
  }
}
