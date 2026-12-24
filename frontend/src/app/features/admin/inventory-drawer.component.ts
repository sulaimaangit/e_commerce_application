import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, input, output, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { BadgeComponent } from '../../shared/badge.component';
import { CopyButtonComponent } from '../../shared/copy-button.component';
import { apiErrorMessage } from '../../core/forms/api-field-errors';
import { AdminService } from './admin.service';
import { InventoryDetail, StockChange } from './admin.models';
import { IST, IST_DATE_TIME, MOVEMENT_LABEL, STOCK_STATUS_LABEL, stockTone } from './admin-labels';
import { StockAdjustDialogComponent } from './stock-adjust-dialog.component';

/** Side panel for one product: stock figures, low-stock threshold, actions and the movement history. */
@Component({
  selector: 'app-inventory-drawer',
  imports: [DatePipe, ReactiveFormsModule, BadgeComponent, CopyButtonComponent, StockAdjustDialogComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="backdrop" (click)="closed.emit()" aria-hidden="true"></div>
    <aside class="drawer surface" role="dialog" aria-modal="true" aria-label="Product stock details" (keydown.escape)="closed.emit()">
      <button class="close" type="button" (click)="closed.emit()" aria-label="Close details">✕</button>
      @if (loading() && !detail()) {
        <div class="skeleton" aria-busy="true" aria-label="Loading stock details"></div>
      } @else if (error() && !detail()) {
        <p class="error-text" role="alert">{{ error() }}</p>
        <button class="button button-secondary" type="button" (click)="load()">Try again</button>
      } @else if (detail(); as d) {
        <header>
          <h2>{{ d.stock.name }}</h2>
          <p class="sub">
            <code>{{ d.stock.sku }}</code> <app-copy-button [value]="d.stock.sku" label="SKU" /> · {{ d.stock.brand }} ·
            {{ d.stock.category }}{{ d.stock.subcategory ? ' › ' + d.stock.subcategory : '' }}
          </p>
          <app-badge [tone]="tone(d.stock.status)">{{ statusLabel[d.stock.status] }}</app-badge>
        </header>

        <div class="figures">
          <div><span>On hand</span><strong>{{ d.stock.onHand }}</strong></div>
          <div><span>Reserved</span><strong>{{ d.stock.reserved }}</strong></div>
          <div><span>Available</span><strong>{{ d.stock.available }}</strong></div>
        </div>

        <div class="actions">
          <button class="button" type="button" (click)="act.set('RESTOCK')">Restock</button>
          <button class="button button-secondary" type="button" (click)="act.set('ADJUSTMENT')">Adjust</button>
          <button class="button button-secondary" type="button" (click)="act.set('WRITE_OFF')">Write off</button>
        </div>

        <form class="threshold" [formGroup]="thresholdForm" (ngSubmit)="saveThreshold()">
          <label for="threshold">Low-stock threshold</label>
          <div>
            <input id="threshold" type="number" min="0" step="1" [formControl]="threshold" />
            <button class="button button-secondary" type="submit" [disabled]="busy() || threshold.invalid || !thresholdChanged()">Save</button>
          </div>
          <small>A product counts as low stock when its available quantity is at or below this number (default 5).</small>
          @if (thresholdMessage()) { <small class="ok" role="status">{{ thresholdMessage() }}</small> }
        </form>
        @if (error()) { <p class="error-text" role="alert">{{ error() }}</p> }

        <h3>Stock history <small>({{ d.movementsTotal }} total)</small></h3>
        <div class="table-wrap">
          <table>
            <thead>
              <tr><th scope="col">When (IST)</th><th scope="col">Change</th><th scope="col" class="num">Qty</th><th scope="col" class="num">On hand</th><th scope="col">Reason</th><th scope="col">By</th></tr>
            </thead>
            <tbody>
              @for (m of d.movements; track m.id) {
                <tr>
                  <td>{{ m.at | date: dateTime : ist }}</td>
                  <td>{{ movementLabel[m.type] }}@if (m.orderId) { <small>Order #{{ m.orderId }}</small> }</td>
                  <td class="num" [class.neg]="delta(m) < 0" [class.pos]="delta(m) > 0">
                    {{ delta(m) > 0 ? '+' : '' }}{{ delta(m) }}
                  </td>
                  <td class="num">{{ m.onHandAfter }}</td>
                  <td>{{ m.reason || '—' }}@if (m.note) { <small>{{ m.note }}</small> }</td>
                  <td>{{ m.actor }}</td>
                </tr>
              } @empty {
                <tr><td colspan="6">No movements yet.</td></tr>
              }
            </tbody>
          </table>
        </div>

        @if (act(); as type) {
          <app-stock-adjust-dialog
            [row]="d.stock"
            [type]="type"
            (saved)="onSaved($event)"
            (refreshed)="detail.set($event); changed.emit()"
            (closed)="act.set(null)"
          />
        }
      }
    </aside>
  `,
  styles: `
    .backdrop { position: fixed; inset: 0; background: rgba(0, 0, 0, 0.35); z-index: 50; }
    .drawer { position: fixed; z-index: 51; top: 0; right: 0; bottom: 0; width: min(36rem, 100vw);
      overflow-y: auto; padding: 1.4rem; border-radius: 0; }
    .close { position: absolute; top: 0.8rem; right: 0.8rem; border: 0; background: none; font-size: 1.1rem; cursor: pointer; }
    h2 { margin: 0 2rem 0.3rem 0; font-size: 1.4rem; }
    .sub { color: var(--muted); font-size: 0.88rem; margin: 0 0 0.6rem; }
    .figures { display: grid; grid-template-columns: repeat(3, 1fr); gap: 0.6rem; margin: 1rem 0; }
    .figures div { background: var(--paper); border-radius: 0.8rem; padding: 0.7rem; text-align: center; }
    .figures span { display: block; font-size: 0.75rem; color: var(--muted); }
    .figures strong { font-size: 1.5rem; }
    .actions { display: flex; gap: 0.5rem; flex-wrap: wrap; }
    .threshold { margin: 1.2rem 0; display: grid; gap: 0.3rem; }
    .threshold label { font-weight: 700; font-size: 0.85rem; }
    .threshold div { display: flex; gap: 0.5rem; }
    .threshold input { width: 7rem; min-height: 2.5rem; border: 1px solid var(--line); border-radius: 0.55rem; padding: 0 0.6rem; }
    .threshold small { color: var(--muted); } .threshold .ok { color: var(--brand); font-weight: 700; }
    h3 { margin: 1.2rem 0 0.5rem; font-size: 1rem; } h3 small { color: var(--muted); font-weight: 400; }
    .table-wrap { overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; font-size: 0.82rem; }
    th, td { padding: 0.5rem; text-align: left; border-bottom: 1px solid var(--line); vertical-align: top; }
    th { font-size: 0.7rem; text-transform: uppercase; letter-spacing: 0.05em; color: var(--muted); }
    td small { display: block; color: var(--muted); }
    .num { text-align: right; white-space: nowrap; } .pos { color: #17603a; font-weight: 700; } .neg { color: #912323; font-weight: 700; }
    .skeleton { height: 20rem; border-radius: 1rem; background: linear-gradient(100deg, #e8ebf3 20%, #f3f5fa 40%, #e8ebf3 60%); background-size: 200% 100%; animation: shimmer 1.4s infinite; }
    @keyframes shimmer { to { background-position-x: -200%; } }
  `,
})
export class InventoryDrawerComponent implements OnInit {
  private readonly admin = inject(AdminService);

  readonly productId = input.required<number>();
  readonly closed = output<void>();
  /** Stock figures changed, so the list behind the drawer should refresh. */
  readonly changed = output<void>();

  readonly ist = IST;
  readonly dateTime = IST_DATE_TIME;
  readonly statusLabel = STOCK_STATUS_LABEL;
  readonly movementLabel = MOVEMENT_LABEL;
  readonly tone = stockTone;

  readonly detail = signal<InventoryDetail | null>(null);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly thresholdMessage = signal('');
  readonly act = signal<StockChange | null>(null);
  readonly threshold = new FormControl(5, { nonNullable: true, validators: [Validators.required, Validators.min(0)] });
  /** Without a [formGroup] the form does a native submit (a full page reload) and (ngSubmit) never fires. */
  readonly thresholdForm = new FormGroup({ threshold: this.threshold });
  /** A method, not a computed: form control values are not signals, so a computed would never update. */
  thresholdChanged(): boolean {
    return this.threshold.value !== this.detail()?.stock.lowStockThreshold;
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.admin.inventoryDetail(this.productId()).subscribe({
      next: (detail) => {
        this.setDetail(detail);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(apiErrorMessage(e, 'Could not load this product.'));
        this.loading.set(false);
      },
    });
  }

  /** What a movement did to the stock the admin cares about: on-hand, or the hold for order events. */
  delta(movement: { onHandDelta: number; reservedDelta: number }): number {
    return movement.onHandDelta !== 0 ? movement.onHandDelta : movement.reservedDelta;
  }

  onSaved(detail: InventoryDetail): void {
    this.act.set(null);
    this.setDetail(detail);
    this.changed.emit();
  }

  saveThreshold(): void {
    if (this.threshold.invalid || this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    this.thresholdMessage.set('');
    this.admin.setThreshold(this.productId(), this.threshold.value).subscribe({
      next: () => {
        this.busy.set(false);
        this.thresholdMessage.set('Threshold saved.');
        this.changed.emit();
        this.load();
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(apiErrorMessage(e, 'Could not save the threshold.'));
      },
    });
  }

  private setDetail(detail: InventoryDetail): void {
    this.detail.set(detail);
    this.threshold.setValue(detail.stock.lowStockThreshold, { emitEvent: false });
  }
}
