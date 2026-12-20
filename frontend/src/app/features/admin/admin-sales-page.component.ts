import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { SalesReport } from './admin.models';
import { AdminService } from './admin.service';

@Component({
  selector: 'app-admin-sales-page',
  imports: [CurrencyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-sales-page.component.html',
  styleUrl: './admin-sales-page.component.scss',
})
export class AdminSalesPageComponent implements OnInit {
  private readonly admin = inject(AdminService);
  readonly report = signal<SalesReport | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');

  ngOnInit(): void {
    this.admin.salesReport().subscribe({
      next: (report) => {
        this.report.set(report);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(error.message || 'Could not load the sales report.');
        this.loading.set(false);
      },
    });
  }
}
