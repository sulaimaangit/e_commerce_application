import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Product } from '../core/models/api.models';
import { categoryIcon } from './category-icons';

@Component({
  selector: 'app-product-card',
  imports: [RouterLink, CurrencyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './product-card.component.html',
  styleUrl: './product-card.component.scss',
})
export class ProductCardComponent {
  readonly product = input.required<Product>();
  readonly priority = input(false);
  /** Set when the product's image URL fails to load, so the category placeholder shows instead. */
  readonly imageFailed = signal(false);
  readonly icon = computed(() => categoryIcon(this.product().category));
}
