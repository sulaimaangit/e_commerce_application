import { ChangeDetectionStrategy, Component, effect, inject, input, output, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { apiErrorMessage, applyApiFieldErrors, clearApiFieldErrors, serverFieldError } from '../../../core/forms/api-field-errors';
import { SavedAddress } from '../user.models';
import { UserService } from '../user.service';
import { ACCOUNT_FORM_STYLES } from './account-styles';

type Field = 'label' | 'recipientName' | 'phone' | 'line1' | 'line2' | 'landmark' | 'city' | 'state' | 'pincode';

/** Adds or edits one saved address. States come from the server's fixed list; the PIN code is six digits. */
@Component({
  selector: 'app-address-form',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: ACCOUNT_FORM_STYLES,
  template: `
    <form [formGroup]="form" (ngSubmit)="save()" novalidate>
      <label for="ad-label">Label</label>
      <input id="ad-label" formControlName="label" maxlength="30" placeholder="Home, Office…" />
      @if (showError('label')) { <small class="alert">{{ fieldError('label', 'Give the address a label.') }}</small> }

      <div class="row">
        <div>
          <label for="ad-name">Recipient name</label>
          <input id="ad-name" formControlName="recipientName" maxlength="100" autocomplete="name" />
          @if (showError('recipientName')) { <small class="alert">{{ fieldError('recipientName', 'Enter the recipient name.') }}</small> }
        </div>
        <div>
          <label for="ad-phone">Mobile number</label>
          <input id="ad-phone" formControlName="phone" inputmode="tel" autocomplete="tel" />
          @if (showError('phone')) { <small class="alert">{{ fieldError('phone', 'Enter a 10-digit Indian mobile number.') }}</small> }
        </div>
      </div>

      <label for="ad-line1">Address</label>
      <input id="ad-line1" formControlName="line1" maxlength="200" autocomplete="address-line1" />
      @if (showError('line1')) { <small class="alert">{{ fieldError('line1', 'Enter the street address.') }}</small> }

      <label for="ad-line2">Apartment, area (optional)</label>
      <input id="ad-line2" formControlName="line2" maxlength="200" autocomplete="address-line2" />

      <label for="ad-landmark">Landmark (optional)</label>
      <input id="ad-landmark" formControlName="landmark" maxlength="100" />

      <div class="row">
        <div>
          <label for="ad-city">City</label>
          <input id="ad-city" formControlName="city" maxlength="100" autocomplete="address-level2" />
          @if (showError('city')) { <small class="alert">{{ fieldError('city', 'Enter your city.') }}</small> }
        </div>
        <div>
          <label for="ad-pin">PIN code</label>
          <input id="ad-pin" formControlName="pincode" maxlength="6" inputmode="numeric" autocomplete="postal-code" />
          @if (showError('pincode')) { <small class="alert">{{ fieldError('pincode', 'Enter a 6-digit PIN code that does not start with 0.') }}</small> }
        </div>
      </div>

      <label for="ad-state">State / union territory</label>
      <select id="ad-state" formControlName="state" autocomplete="address-level1">
        <option value="">Select a state</option>
        @for (state of states(); track state) { <option [value]="state">{{ state }}</option> }
      </select>
      @if (showError('state')) { <small class="alert">{{ fieldError('state', 'Choose a state or union territory.') }}</small> }

      <label class="check"><input type="checkbox" formControlName="isDefault" /> Use as my default address</label>

      @if (error()) { <p class="alert" role="alert">{{ error() }}</p> }
      <div class="actions">
        <button class="button" type="submit" [disabled]="pending()">{{ pending() ? 'Saving…' : address() ? 'Save address' : 'Add address' }}</button>
        <button class="button button-secondary" type="button" (click)="cancelled.emit()">Cancel</button>
      </div>
    </form>
  `,
})
export class AddressFormComponent {
  private readonly fb = inject(FormBuilder);
  private readonly users = inject(UserService);

  /** The address being edited, or null/undefined to add a new one. */
  readonly address = input<SavedAddress | null>(null);
  readonly states = input<string[]>([]);
  readonly saved = output<SavedAddress>();
  readonly cancelled = output<void>();
  readonly dirtyChange = output<boolean>();
  readonly pending = signal(false);
  readonly error = signal('');

  readonly form = this.fb.nonNullable.group({
    label: ['', [Validators.required, Validators.maxLength(30)]],
    recipientName: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(100)]],
    phone: ['', [Validators.required, Validators.pattern(/^[+]?[0-9 ()-]{10,18}$/)]],
    line1: ['', [Validators.required, Validators.maxLength(200)]],
    line2: ['', Validators.maxLength(200)],
    landmark: ['', Validators.maxLength(100)],
    city: ['', [Validators.required, Validators.maxLength(100)]],
    state: ['', Validators.required],
    pincode: ['', [Validators.required, Validators.pattern(/^[1-9][0-9]{5}$/)]],
    isDefault: [false],
  });

  constructor() {
    effect(() => {
      const a = this.address();
      this.form.reset({
        label: a?.label ?? '',
        recipientName: a?.recipientName ?? '',
        phone: a?.phone ?? '',
        line1: a?.line1 ?? '',
        line2: a?.line2 ?? '',
        landmark: a?.landmark ?? '',
        city: a?.city ?? '',
        state: a?.state ?? '',
        pincode: a?.pincode ?? '',
        isDefault: a?.isDefault ?? false,
      });
      this.form.markAsPristine();
    });
    this.form.valueChanges.subscribe(() => this.dirtyChange.emit(this.form.dirty));
  }

  showError(field: Field): boolean {
    const control = this.form.controls[field];
    return control.invalid && (control.touched || control.dirty);
  }
  fieldError(field: Field, fallback: string): string {
    return serverFieldError(this.form.controls[field], fallback);
  }

  save(): void {
    clearApiFieldErrors(this.form);
    this.form.markAllAsTouched();
    if (this.form.invalid || this.pending()) return;
    this.pending.set(true);
    this.error.set('');
    const v = this.form.getRawValue();
    const input = {
      label: v.label.trim(),
      recipientName: v.recipientName.trim(),
      phone: v.phone.trim(),
      line1: v.line1.trim(),
      line2: v.line2.trim() || null,
      landmark: v.landmark.trim() || null,
      city: v.city.trim(),
      state: v.state,
      pincode: v.pincode.trim(),
      isDefault: v.isDefault,
    };
    const request = this.address() ? this.users.updateAddress(this.address()!.id, input) : this.users.addAddress(input);
    request.subscribe({
      next: (saved) => {
        this.pending.set(false);
        this.form.markAsPristine();
        this.dirtyChange.emit(false);
        this.saved.emit(saved);
      },
      error: (e) => {
        this.pending.set(false);
        const mapped = applyApiFieldErrors(this.form, e);
        this.error.set(mapped ? '' : apiErrorMessage(e, 'We could not save this address.'));
      },
    });
  }
}
