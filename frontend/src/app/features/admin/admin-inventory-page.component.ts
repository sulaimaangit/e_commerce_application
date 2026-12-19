import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { AdminService } from './admin.service';
import { InventoryStock } from './admin.models';

@Component({
  selector: 'app-admin-inventory-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page">
    <span class="eyebrow">Catalog</span>
    <h1>Inventory lookup</h1>
    <p>Check available, reserved, and total stock for a product.</p>
    <form class="surface lookup" (submit)="$event.preventDefault(); lookup()">
      <label for="product-id">Product ID</label>
      <input
        id="product-id"
        type="number"
        min="1"
        inputmode="numeric"
        [value]="productId()"
        (input)="setProductId($event)"
      />
      <button class="button" type="submit" [disabled]="productId() < 1 || loading()">
        {{ loading() ? 'Checking…' : 'Check stock' }}
      </button>
    </form>
    @if (error()) {
      <p class="error-text" role="alert">{{ error() }}</p>
    }
    @if (stock(); as value) {
      <dl class="surface result">
        <div>
          <dt>Product</dt>
          <dd>#{{ value.productId }}</dd>
        </div>
        <div>
          <dt>Available</dt>
          <dd>{{ value.availableQuantity }}</dd>
        </div>
        <div>
          <dt>Reserved</dt>
          <dd>{{ value.reservedQuantity }}</dd>
        </div>
        <div>
          <dt>Total</dt>
          <dd>{{ value.totalQuantity }}</dd>
        </div>
      </dl>
    }
    <p class="hint">Stock adjustments are not supported by the backend yet.</p>
  </section>`,
  styles: [
    `
      .page {
        padding-block: 3rem;
        max-width: 48rem;
      }
      .page h1 {
        font-size: 2.7rem;
        letter-spacing: -0.06em;
      }
      .page > p {
        color: var(--muted);
      }
      .lookup {
        display: grid;
        gap: 0.8rem;
        padding: 1.2rem;
        margin-top: 1.5rem;
      }
      .lookup label {
        font-size: 0.85rem;
        font-weight: 700;
      }
      .lookup input {
        min-height: 2.75rem;
        border: 1px solid var(--line);
        border-radius: 0.55rem;
        padding: 0.65rem;
        background: #fff;
      }
      .lookup button {
        justify-self: start;
      }
      .result {
        margin-top: 1rem;
        padding: 1rem;
      }
      .result div {
        display: flex;
        justify-content: space-between;
        padding: 0.65rem 0;
        border-bottom: 1px solid var(--line);
      }
      .result div:last-child {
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
        font-size: 0.82rem;
      }
    `,
  ],
})
export class AdminInventoryPageComponent {
  private readonly service = inject(AdminService);
  readonly productId = signal(1);
  readonly stock = signal<InventoryStock | null>(null);
  readonly loading = signal(false);
  readonly error = signal('');

  setProductId(event: Event): void {
    this.productId.set(Number((event.target as HTMLInputElement).value));
  }

  lookup(): void {
    if (this.productId() < 1 || this.loading()) return;
    this.loading.set(true);
    this.error.set('');
    this.stock.set(null);
    this.service.stock(this.productId()).subscribe({
      next: (stock) => {
        this.stock.set(stock);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(error.message);
        this.loading.set(false);
      },
    });
  }
}
