import { ChangeDetectionStrategy, Component } from '@angular/core';

@Component({
  selector: 'app-addresses-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './addresses-page.component.html',
  styleUrl: './addresses-page.component.scss',
})
export class AddressesPageComponent {}
