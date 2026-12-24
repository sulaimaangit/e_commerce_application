import { ChangeDetectionStrategy, Component, OnInit, computed, inject, output, signal } from '@angular/core';
import { forkJoin } from 'rxjs';
import { apiErrorMessage } from '../../../core/forms/api-field-errors';
import { ConfirmService } from '../../../core/services/confirm.service';
import { ToastService } from '../../../core/services/toast.service';
import { MAX_ADDRESSES, SavedAddress } from '../user.models';
import { UserService } from '../user.service';
import { AddressFormComponent } from './address-form.component';
import { ACCOUNT_FORM_STYLES } from './account-styles';

/** Saved delivery addresses: add, edit, delete, and choose the default (the one checkout preselects). */
@Component({
  selector: 'app-account-addresses',
  imports: [AddressFormComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: ACCOUNT_FORM_STYLES + `ul { list-style: none; padding: 0; margin: 0 0 1rem; display: grid; gap: 0.8rem; }
    li { border: 1px solid var(--line); border-radius: var(--radius); padding: 1rem; background: #fff; }
    li.default { border-color: var(--brand); }
    .head { display: flex; justify-content: space-between; align-items: center; gap: 0.6rem; flex-wrap: wrap; }
    .tag { font-size: 0.72rem; font-weight: 800; color: var(--brand); background: var(--brand-tint); border-radius: 999px; padding: 0.1rem 0.6rem; }
    address { font-style: normal; line-height: 1.5; margin: 0.4rem 0; }
    .link { font: inherit; font-weight: 700; font-size: 0.85rem; color: var(--brand); background: none; border: 0; padding: 0.2rem 0.4rem; cursor: pointer; }
    .link.danger { color: var(--danger); } .empty { color: var(--muted); }
    .skeleton { height: 7rem; border-radius: var(--radius); background: linear-gradient(100deg, #e8ebf3 20%, #f3f5fa 40%, #e8ebf3 60%); background-size: 200% 100%; animation: shimmer 1.4s infinite; }
    @keyframes shimmer { to { background-position-x: -200%; } }`,
  template: `
    @if (loading()) {
      <div class="skeleton" aria-busy="true" aria-label="Loading addresses"></div>
    } @else if (error()) {
      <p class="alert" role="alert">{{ error() }}</p>
      <button class="button button-secondary" type="button" (click)="load()">Try again</button>
    } @else {
      @if (!editing()) {
        @if (!addresses().length) {
          <p class="empty">You haven't saved an address yet. Add one and checkout will fill it in for you.</p>
        }
        <ul>
          @for (a of addresses(); track a.id) {
            <li [class.default]="a.isDefault">
              <div class="head">
                <strong>{{ a.label }}</strong>
                @if (a.isDefault) { <span class="tag">Default</span> }
              </div>
              <address>
                {{ a.recipientName }}<br />{{ a.line1 }}@if (a.line2) { , {{ a.line2 }} }<br />
                @if (a.landmark) { {{ a.landmark }}<br /> }
                {{ a.city }}, {{ a.state }} {{ a.pincode }}<br />{{ a.phone }}
              </address>
              <button class="link" type="button" (click)="edit(a)" [attr.aria-label]="'Edit ' + a.label">Edit</button>
              @if (!a.isDefault) {
                <button class="link" type="button" (click)="makeDefault(a)" [attr.aria-label]="'Make ' + a.label + ' the default'">Make default</button>
              }
              <button class="link danger" type="button" (click)="remove(a)" [attr.aria-label]="'Delete ' + a.label">Delete</button>
            </li>
          }
        </ul>
        @if (atLimit()) {
          <p class="hint" role="note">You've saved the maximum of {{ max }} addresses. Delete one to add another.</p>
        }
        <button class="button" type="button" [disabled]="atLimit()" (click)="startAdd()">Add an address</button>
      } @else {
        <h3>{{ editing() === 'new' ? 'New address' : 'Edit address' }}</h3>
        <app-address-form
          [address]="editing() === 'new' ? null : $any(editing())"
          [states]="states()"
          (saved)="onSaved($event)"
          (cancelled)="editing.set(null); dirtyChange.emit(false)"
          (dirtyChange)="dirtyChange.emit($event)"
        />
      }
    }
  `,
})
export class AccountAddressesComponent implements OnInit {
  private readonly users = inject(UserService);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);

  readonly dirtyChange = output<boolean>();
  readonly max = MAX_ADDRESSES;
  readonly addresses = signal<SavedAddress[]>([]);
  readonly states = signal<string[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly editing = signal<SavedAddress | 'new' | null>(null);
  readonly atLimit = computed(() => this.addresses().length >= MAX_ADDRESSES);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    forkJoin({ addresses: this.users.addresses(), states: this.users.states() }).subscribe({
      next: ({ addresses, states }) => {
        this.addresses.set(addresses);
        this.states.set(states);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(apiErrorMessage(e, 'We could not load your addresses.'));
        this.loading.set(false);
      },
    });
  }

  startAdd(): void {
    this.editing.set('new');
  }
  edit(address: SavedAddress): void {
    this.editing.set(address);
  }

  onSaved(address: SavedAddress): void {
    this.editing.set(null);
    this.toast.show(`Address “${address.label}” saved.`);
    this.reloadList();
  }

  makeDefault(address: SavedAddress): void {
    this.users.makeDefault(address.id).subscribe({
      next: () => {
        this.toast.show(`“${address.label}” is now your default address.`);
        this.reloadList();
      },
      error: (e) => this.toast.show(apiErrorMessage(e, 'We could not change your default address.')),
    });
  }

  async remove(address: SavedAddress): Promise<void> {
    const sure = await this.confirm.ask({
      title: 'Delete this address?',
      message: `“${address.label}” will be removed from your saved addresses. Orders you've already placed are not affected.`,
      confirmLabel: 'Delete',
      danger: true,
    });
    if (!sure) return;
    this.users.deleteAddress(address.id).subscribe({
      next: () => {
        this.toast.show('Address deleted.');
        this.reloadList();
      },
      error: (e) => this.toast.show(apiErrorMessage(e, 'We could not delete that address.')),
    });
  }

  private reloadList(): void {
    this.users.addresses().subscribe({
      next: (addresses) => this.addresses.set(addresses),
      error: (e) => this.error.set(apiErrorMessage(e, 'We could not refresh your addresses.')),
    });
  }
}
