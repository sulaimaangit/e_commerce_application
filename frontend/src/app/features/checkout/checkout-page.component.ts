import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { catchError, forkJoin, of } from 'rxjs';
import { Router, RouterLink } from '@angular/router';
import { Cart, CheckoutPaymentMethod, ShippingAddressInput } from '../../core/models/api.models';
import { AuthState } from '../../core/services/auth-state.service';
import { applyApiFieldErrors, clearApiFieldErrors, serverFieldError } from '../../core/forms/api-field-errors';
import { CartService } from '../cart/cart.service';
import { ToastService } from '../../core/services/toast.service';
import { EmailVerification } from '../auth/email-verification.service';
import { OrderService } from '../orders/order.service';
import { SavedAddress } from '../user/user.models';
import { UserService } from '../user/user.service';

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
  private readonly users = inject(UserService);
  private readonly toast = inject(ToastService);
  readonly verification = inject(EmailVerification);
  /** Ordering needs a verified email. The server enforces it too; this just explains it instead of failing. */
  readonly unverified = computed(() => !this.auth.isEmailVerified());
  readonly email = computed(() => this.auth.user()?.email ?? '');
  readonly checking = signal(false);

  readonly paymentChoices = PAYMENT_CHOICES;
  readonly cart = signal<Cart | null>(null);
  readonly loading = signal(true);
  readonly pending = signal(false);
  readonly error = signal('');
  /** The customer's saved addresses (empty for a first-time buyer or if they could not be loaded). */
  readonly saved = signal<SavedAddress[]>([]);
  readonly states = signal<string[]>([]);
  /** The saved address chosen, or 'new' to type one in. */
  readonly choice = signal<number | 'new'>('new');

  readonly form = this.fb.nonNullable.group({
    paymentMethod: ['CARD' as CheckoutPaymentMethod, Validators.required],
    recipientName: ['', [Validators.required, Validators.maxLength(150)]],
    phone: ['', [Validators.required, Validators.pattern(/^[+]?[0-9 ()-]{7,20}$/)]],
    line1: ['', [Validators.required, Validators.maxLength(200)]],
    line2: ['', Validators.maxLength(200)],
    city: ['', [Validators.required, Validators.maxLength(100)]],
    state: ['', [Validators.required, Validators.maxLength(100)]],
    postalCode: ['', [Validators.required, Validators.pattern(/^[1-9][0-9]{5}$/)]],
    saveAddress: [false],
    label: ['Home', Validators.maxLength(30)],
  });

  ngOnInit(): void {
    this.form.controls.recipientName.setValue(this.auth.user()?.name ?? '');
    // Saved addresses are a convenience: if they cannot be loaded the buyer simply types the address.
    forkJoin({
      cart: this.cartService.get(),
      addresses: this.users.addresses().pipe(catchError(() => of([] as SavedAddress[]))),
      states: this.users.states().pipe(catchError(() => of([] as string[]))),
    }).subscribe({
      next: ({ cart, addresses, states }) => {
        this.cart.set(cart);
        this.saved.set(addresses);
        this.states.set(states);
        const preselected = addresses.find((a) => a.isDefault) ?? addresses[0];
        this.choice.set(preselected ? preselected.id : 'new');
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

  /** The address that will be sent with the order, or null if the form for a new one is not valid yet. */
  /** The user clicked the email link in another tab: ask for a token that says so. */
  checkVerified(): void {
    this.checking.set(true);
    this.verification.refreshSession().subscribe({
      next: () => {
        this.checking.set(false);
        this.toast.show(this.auth.isEmailVerified() ? 'Thanks, your email is verified.' : 'Not verified yet. Open the link in the email we sent.');
      },
      error: () => {
        this.checking.set(false);
        this.toast.show('We could not check right now. Please try again.');
      },
    });
  }

  private shippingAddress(): ShippingAddressInput | null {
    const choice = this.choice();
    if (choice !== 'new') {
      const a = this.saved().find((address) => address.id === choice);
      if (!a) return null;
      return {
        recipientName: a.recipientName,
        phone: a.phone,
        line1: a.line1,
        line2: [a.line2, a.landmark].filter((part) => !!part).join(', ') || undefined,
        city: a.city,
        state: a.state,
        postalCode: a.pincode,
        country: 'IN',
      };
    }
    this.form.markAllAsTouched();
    const { paymentMethod, saveAddress, label, ...address } = this.form.getRawValue();
    void paymentMethod;
    void saveAddress;
    void label;
    if (this.addressControlsInvalid()) return null;
    return { ...address, line2: address.line2.trim() || undefined, country: 'IN' };
  }

  private addressControlsInvalid(): boolean {
    const c = this.form.controls;
    return [c.recipientName, c.phone, c.line1, c.line2, c.city, c.state, c.postalCode].some((control) => control.invalid);
  }

  /**
   * @param retrying true when called again after the session was refreshed because the server said the email was
   * not verified (the address is not saved a second time).
   */
  placeOrder(retrying = false): void {
    const cart = this.cart();
    if (!cart?.items.length || this.pending()) return;
    if (this.unverified() && !retrying) return;
    const address = this.shippingAddress();
    if (!address || this.form.controls.paymentMethod.invalid) return;
    clearApiFieldErrors(this.form);
    this.pending.set(true);
    this.error.set('');
    const { paymentMethod, saveAddress, label } = this.form.getRawValue();
    if (!retrying && this.choice() === 'new' && saveAddress) this.saveForNextTime(address, label.trim() || 'Home');
    this.orders
      .create(
        cart.items.map((item) => ({ productId: item.productId, quantity: item.quantity })),
        { paymentMethod, shippingAddress: address },
      )
      .subscribe({
        next: (order) => {
          this.pending.set(false);
          void this.router.navigate(['/checkout/confirmation', order.id]);
        },
        error: (error) => {
          if (error?.code === 'EMAIL_NOT_VERIFIED' && !retrying) {
            // maybe the link was clicked in another tab: pick up a fresh token, and go on if it now says verified
            this.verification.refreshSession().subscribe({
              next: () => {
                this.pending.set(false);
                if (this.auth.isEmailVerified()) this.placeOrder(true);
              },
              error: () => this.pending.set(false),
            });
            return;
          }
          if (error?.code === 'EMAIL_NOT_VERIFIED') {
            this.pending.set(false);
            return; // the notice above the button already explains it
          }
          if (!applyApiFieldErrors(this.form, error)) this.error.set(error.message);
          this.pending.set(false);
        },
      });
  }

  /** Best effort: a failure to save the address must never stop the order. */
  private saveForNextTime(address: ShippingAddressInput, label: string): void {
    this.users
      .addAddress({
        label,
        recipientName: address.recipientName,
        phone: address.phone,
        line1: address.line1,
        line2: address.line2 ?? null,
        landmark: null,
        city: address.city,
        state: address.state,
        pincode: address.postalCode,
        isDefault: this.saved().length === 0,
      })
      .subscribe({
        next: () => this.toast.show('Address saved to your account.'),
        error: () => this.toast.show('Your order is going ahead, but the address could not be saved.'),
      });
  }
}
