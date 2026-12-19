import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { AdminService } from './admin.service';
import { InventoryStock } from './admin.models';

@Component({
  selector: 'app-admin-inventory-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-inventory-page.component.html',
  styleUrl: './admin-inventory-page.component.scss',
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
