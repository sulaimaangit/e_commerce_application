import { ChangeDetectionStrategy, Component } from '@angular/core';

@Component({
  selector: 'app-admin-sales-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-sales-page.component.html',
  styleUrl: './admin-sales-page.component.scss',
})
export class AdminSalesPageComponent {}
