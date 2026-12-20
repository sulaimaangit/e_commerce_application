import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Cart, CheckoutPaymentMethod } from '../../core/models/api.models';
import { AuthState } from '../../core/services/auth-state.service';
import { applyApiFieldErrors, clearApiFieldErrors, serverFieldError } from '../../core/forms/api-field-errors';
import { CartService } from '../cart/cart.service';
import { OrderService } from '../orders/order.service';

export const PAYMENT_CHOICES: { value: CheckoutPaymentMethod; label: string; hint: string }[] = [
  { value: 'CARD', label: 'Credit / debit card', hint: 'Pay securely online' },
  { value: 'UPI', label: 'UPI', hint: 'Pay with any UPI app' },
  { value: 'NET_BANKING', label: 'Net banking', hint: 'Pay from your bank account' },
  { value: 'CASH_ON_DELIVERY', label: 'Cash on delivery', hint: 'Pay when it arrives' },
];

@Component({
  selector: 'app-checkout-page',
  imports: [RouterLink, CurrencyPipe, ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './checkout-page.component.html',
  styleUrl: './checkout-page.component.scss',
})
export class CheckoutPageComponent implements OnInit {
  private readonly cartService = inject(CartService);
  private readonly orders = inject(OrderService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthState);

  readonly paymentChoices = PAYMENT_CHOICES;
  readonly cart = signal<Cart | null>(null);
  readonly loading = signal(true);
  readonly pending = signal(false);
  readonly error = signal('');

  readonly form = this.fb.nonNullable.group({
    paymentMethod: ['CARD' as CheckoutPaymentMethod, Validators.required],
    recipientName: ['', [Validators.required, Validators.maxLength(150)]],
    phone: ['', [Validators.required, Validators.pattern(/^[+]?[0-9 ()-]{7,20}$/)]],
    line1: ['', [Validators.required, Validators.maxLength(200)]],
    line2: ['', Validators.maxLength(200)],
    city: ['', [Validators.required, Validators.maxLength(100)]],
    state: ['', [Validators.required, Validators.maxLength(100)]],
    postalCode: ['', [Validators.required, Validators.pattern(/^[1-9][0-9]{5}$/)]],
  });

  ngOnInit(): void {
    this.form.controls.recipientName.setValue(this.auth.user()?.name ?? '');
    this.cartService.get().subscribe({
      next: (cart) => {
        this.cart.set(cart);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(error.message);
        this.loading.set(false);
      },
    });
  }

  showError(field: keyof typeof this.form.controls): boolean {
    const control = this.form.controls[field];
    return control.invalid && (control.touched || control.dirty);
  }
  fieldError(field: keyof typeof this.form.controls, fallback: string): string {
    return serverFieldError(this.form.controls[field], fallback);
  }

  placeOrder(): void {
    const cart = this.cart();
    this.form.markAllAsTouched();
    if (!cart?.items.length || this.pending() || this.form.invalid) return;
    clearApiFieldErrors(this.form);
    this.pending.set(true);
    this.error.set('');
    const { paymentMethod, ...address } = this.form.getRawValue();
    this.orders
      .create(
        cart.items.map((item) => ({ productId: item.productId, quantity: item.quantity })),
        {
          paymentMethod,
          shippingAddress: { ...address, line2: address.line2.trim() || undefined, country: 'IN' },
        },
      )
      .subscribe({
        next: (order) => {
          this.pending.set(false);
          void this.router.navigate(['/checkout/confirmation', order.id]);
        },
        error: (error) => {
          if (!applyApiFieldErrors(this.form, error)) this.error.set(error.message);
          this.pending.set(false);
        },
      });
  }
}
