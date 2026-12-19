import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
@Component({
  selector: 'app-quantity-input',
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './quantity-input.component.html',
  styleUrl: './quantity-input.component.scss',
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
