import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, ValidatorFn, Validators } from '@angular/forms';
import { apiErrorMessage } from '../../core/forms/api-field-errors';
import { AdminService } from './admin.service';
import { InventoryDetail, InventoryRow, StockChange } from './admin.models';

/** Whitespace alone is not a reason. */
const filled: ValidatorFn = (control) => (String(control.value ?? '').trim() ? null : { required: true });

const TITLES: Record<StockChange, string> = {
  RESTOCK: 'Restock',
  ADJUSTMENT: 'Adjust count',
  WRITE_OFF: 'Write off',
};
const REASONS: Record<StockChange, string[]> = {
  RESTOCK: ['Supplier delivery', 'Customer return', 'Transfer in'],
  ADJUSTMENT: ['Stock count correction', 'Found during audit', 'Data entry error'],
  WRITE_OFF: ['Damaged', 'Lost or stolen', 'Defective', 'Expired'],
};

/** Restock / adjust / write-off with a required reason, a review step and clear server errors. */
@Component({
  selector: 'app-stock-adjust-dialog',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="backdrop" (click)="closed.emit()" aria-hidden="true"></div>
    <div class="dialog surface" role="dialog" aria-modal="true" [attr.aria-label]="title() + ' ' + row().name"
      (keydown.escape)="closed.emit()">
      <h2>{{ title() }}</h2>
      <p class="product"><strong>{{ row().name }}</strong> <small>{{ row().sku }}</small></p>
      <p class="current">
        On hand <strong>{{ row().onHand }}</strong> · Reserved <strong>{{ row().reserved }}</strong> · Available
        <strong>{{ row().available }}</strong>
      </p>

      @if (step() === 'edit') {
        <form [formGroup]="form" (ngSubmit)="review()" novalidate>
          <label for="adj-qty">{{ quantityLabel() }}</label>
          <input id="adj-qty" type="number" min="0" step="1" formControlName="quantity" autofocus />
          @if (quantityError(); as message) { <small class="error-text" role="alert">{{ message }}</small> }

          <label for="adj-reason">Reason (required)</label>
          <input id="adj-reason" formControlName="reason" maxlength="60" list="adj-reasons" autocomplete="off" />
          <datalist id="adj-reasons">
            @for (reason of reasons(); track reason) { <option [value]="reason"></option> }
          </datalist>
          @if (reasonTouched() && form.controls.reason.invalid) {
            <small class="error-text" role="alert">Enter a reason for this change.</small>
          }
          @if (fieldError('reason'); as message) { <small class="error-text" role="alert">{{ message }}</small> }

          <label for="adj-note">Note (optional)</label>
          <textarea id="adj-note" formControlName="note" rows="2" maxlength="300"></textarea>

          @if (error()) { <p class="error-text" role="alert">{{ error() }}</p> }
          @if (stale()) {
            <button class="button button-secondary" type="button" (click)="reloadLatest()" [disabled]="busy()">
              Reload latest numbers
            </button>
          }
          <div class="buttons">
            <button class="button button-secondary" type="button" (click)="closed.emit()">Cancel</button>
            <button class="button" type="submit" [disabled]="busy()">Review</button>
          </div>
        </form>
      } @else {
        <div class="review" role="status">
          <p>
            Please confirm: <strong>{{ title() }}</strong>. On hand changes from
            <strong>{{ row().onHand }} → {{ newOnHand() }}</strong>
            ({{ delta() > 0 ? '+' : '' }}{{ delta() }}) and available stock becomes
            <strong>{{ newOnHand() - row().reserved }}</strong>.
          </p>
          <p class="why">Reason: {{ form.controls.reason.value }}</p>
        </div>
        @if (error()) { <p class="error-text" role="alert">{{ error() }}</p> }
        <div class="buttons">
          <button class="button button-secondary" type="button" (click)="step.set('edit')" [disabled]="busy()">Back</button>
          <button class="button" type="button" (click)="submit()" [disabled]="busy()">
            {{ busy() ? 'Saving…' : 'Confirm ' + title().toLowerCase() }}
          </button>
        </div>
      }
    </div>
  `,
  styles: `
    .backdrop { position: fixed; inset: 0; background: rgba(0, 0, 0, 0.4); z-index: 60; }
    .dialog { position: fixed; z-index: 61; top: 10vh; left: 50%; transform: translateX(-50%);
      width: min(28rem, calc(100vw - 2rem)); max-height: 85vh; overflow-y: auto; padding: 1.2rem; }
    h2 { margin: 0 0 0.4rem; }
    .product { margin: 0; } .product small { color: var(--muted); margin-left: 0.4rem; }
    .current { color: var(--muted); font-size: 0.88rem; }
    form { display: grid; gap: 0.35rem; }
    label { font-weight: 700; font-size: 0.82rem; margin-top: 0.5rem; }
    input, textarea { min-height: 2.6rem; border: 1px solid var(--line); border-radius: 0.55rem; padding: 0.45rem 0.65rem; width: 100%; }
    .buttons { display: flex; justify-content: flex-end; gap: 0.6rem; margin-top: 1rem; }
    .review { background: var(--paper); border-radius: 0.7rem; padding: 0.8rem 1rem; }
    .why { color: var(--muted); margin: 0.3rem 0 0; }
  `,
})
export class StockAdjustDialogComponent implements OnInit {
  private readonly admin = inject(AdminService);

  readonly row = input.required<InventoryRow>();
  readonly type = input.required<StockChange>();
  /** The change was applied. */
  readonly saved = output<InventoryDetail>();
  /** Newer numbers were fetched after a conflict; the dialog stays open. */
  readonly refreshed = output<InventoryDetail>();
  readonly closed = output<void>();

  readonly step = signal<'edit' | 'review'>('edit');
  readonly busy = signal(false);
  readonly error = signal('');
  readonly stale = signal(false);
  readonly serverFields = signal<Record<string, string>>({});
  readonly reasonTouched = signal(false);

  readonly form = new FormGroup({
    quantity: new FormControl<number | null>(null, [Validators.required]),
    reason: new FormControl('', { nonNullable: true, validators: [filled, Validators.maxLength(60)] }),
    note: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(300)] }),
  });

  readonly title = computed(() => TITLES[this.type()]);
  readonly reasons = computed(() => REASONS[this.type()]);
  readonly quantityLabel = computed(() =>
    this.type() === 'ADJUSTMENT' ? 'Corrected on-hand count' : this.type() === 'RESTOCK' ? 'Units to add' : 'Units to remove',
  );
  readonly newOnHand = signal(0);
  readonly delta = computed(() => this.newOnHand() - this.row().onHand);

  ngOnInit(): void {
    this.form.controls.quantity.valueChanges.subscribe(() => this.error.set(''));
  }

  quantityError(): string {
    const quantity = this.form.controls.quantity.value;
    const server = this.fieldError('quantity');
    if (server) return server;
    if (quantity === null || !this.reasonTouched()) return '';
    return this.validateQuantity(quantity);
  }
  fieldError(field: string): string {
    return this.serverFields()[field] ?? '';
  }

  private validateQuantity(quantity: number): string {
    const row = this.row();
    if (!Number.isInteger(quantity) || quantity < 0) return 'Enter a whole number.';
    if (this.type() !== 'ADJUSTMENT' && quantity < 1) return 'Enter at least 1.';
    const next = this.compute(quantity);
    if (next < row.reserved) {
      return `On hand cannot go below the ${row.reserved} reserved by open orders (currently ${row.onHand}).`;
    }
    if (this.type() === 'ADJUSTMENT' && next === row.onHand) return 'That is already the on-hand count.';
    return '';
  }

  private compute(quantity: number): number {
    const row = this.row();
    return this.type() === 'RESTOCK' ? row.onHand + quantity : this.type() === 'WRITE_OFF' ? row.onHand - quantity : quantity;
  }

  review(): void {
    this.reasonTouched.set(true);
    this.form.markAllAsTouched();
    this.serverFields.set({});
    const quantity = this.form.controls.quantity.value;
    if (quantity === null || this.form.controls.reason.value.trim() === '' || this.validateQuantity(quantity)) return;
    this.newOnHand.set(this.compute(quantity));
    this.error.set('');
    this.step.set('review');
  }

  submit(): void {
    const quantity = this.form.controls.quantity.value;
    if (quantity === null || this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    this.stale.set(false);
    this.admin
      .adjustStock(this.row().productId, {
        type: this.type(),
        quantity,
        reason: this.form.controls.reason.value.trim(),
        note: this.form.controls.note.value.trim() || undefined,
        expectedVersion: this.row().version,
      })
      .subscribe({
        next: (detail) => {
          this.busy.set(false);
          this.saved.emit(detail);
        },
        error: (e: { status?: number; message?: string; fieldErrors?: { field: string; message: string }[] }) => {
          this.busy.set(false);
          this.step.set('edit');
          if (e.status === 409) this.stale.set(true);
          const fields = Object.fromEntries((e.fieldErrors ?? []).map((f) => [f.field, f.message]));
          this.serverFields.set(fields);
          this.error.set(fields['quantity'] || fields['reason'] ? '' : apiErrorMessage(e, 'The change could not be saved.'));
        },
      });
  }

  /** After a conflict: fetch the latest numbers so the admin can re-check the entry against them. */
  reloadLatest(): void {
    this.busy.set(true);
    this.admin.inventoryDetail(this.row().productId).subscribe({
      next: (detail) => {
        this.busy.set(false);
        this.stale.set(false);
        this.error.set('Numbers refreshed — check the entry and review again.');
        this.refreshed.emit(detail);
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(apiErrorMessage(e, 'Could not reload the product.'));
      },
    });
  }
}
