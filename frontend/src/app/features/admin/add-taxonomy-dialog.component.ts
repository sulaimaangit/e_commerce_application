import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { inject } from '@angular/core';
import { TaxonomyService } from '../../core/services/taxonomy.service';
import { apiErrorMessage } from '../../core/forms/api-field-errors';

export type TaxonomyKind = 'brand' | 'category' | 'subcategory';

/** Small inline dialog that creates a brand, category or subcategory and reports the new id. */
@Component({
  selector: 'app-add-taxonomy-dialog',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="backdrop" (click)="closed.emit()" aria-hidden="true"></div>
    <div
      class="dialog surface"
      role="dialog"
      aria-modal="true"
      [attr.aria-label]="'Add new ' + kind()"
      (keydown.escape)="closed.emit()"
    >
      <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
        <h2>Add new {{ kind() }}</h2>
        <label for="taxonomy-name">Name</label>
        <input
          id="taxonomy-name"
          [formControl]="name"
          maxlength="100"
          autocomplete="off"
          autofocus
        />
        @if (fieldError()) {
          <small class="error-text" role="alert">{{ fieldError() }}</small>
        }
        @if (error()) {
          <small class="error-text" role="alert">{{ error() }}</small>
        }
        <div class="buttons">
          <button class="button button-secondary" type="button" (click)="closed.emit()">Cancel</button>
          <button class="button" type="submit" [disabled]="pending() || name.invalid">
            {{ pending() ? 'Adding…' : 'Add ' + kind() }}
          </button>
        </div>
      </form>
    </div>
  `,
  styles: `
    .backdrop {
      position: fixed;
      inset: 0;
      background: rgba(0, 0, 0, 0.4);
      z-index: 40;
    }
    .dialog {
      position: fixed;
      z-index: 41;
      top: 20vh;
      left: 50%;
      transform: translateX(-50%);
      width: min(24rem, calc(100vw - 2rem));
      padding: 1.2rem;
    }
    h2 {
      margin: 0 0 0.8rem;
      font-size: 1.2rem;
      text-transform: capitalize;
    }
    label {
      display: block;
      font-weight: 700;
      font-size: 0.85rem;
      margin-bottom: 0.3rem;
    }
    input {
      width: 100%;
      min-height: 2.75rem;
      border: 1px solid var(--line);
      border-radius: 0.55rem;
      padding: 0.5rem 0.7rem;
    }
    .buttons {
      display: flex;
      justify-content: flex-end;
      gap: 0.6rem;
      margin-top: 1rem;
    }
  `,
})
export class AddTaxonomyDialogComponent {
  private readonly taxonomy = inject(TaxonomyService);

  readonly kind = input.required<TaxonomyKind>();
  /** Parent category, required when {@link kind} is "subcategory". */
  readonly categoryId = input<number | null>(null);
  readonly created = output<number>();
  readonly closed = output<void>();

  readonly name = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.maxLength(100)],
  });
  /** Without a [formGroup] the form does a native submit (a full page reload) and (ngSubmit) never fires. */
  readonly form = new FormGroup({ name: this.name });
  readonly pending = signal(false);
  readonly error = signal('');
  readonly fieldError = signal('');

  submit(): void {
    const name = this.name.value.trim();
    if (!name || this.pending()) return;
    const kind = this.kind();
    const parent = this.categoryId();
    const request =
      kind === 'brand'
        ? this.taxonomy.createBrand({ name })
        : kind === 'category'
          ? this.taxonomy.createCategory({ name })
          : parent === null
            ? null
            : this.taxonomy.createSubcategory(parent, { name });
    if (!request) {
      this.error.set('Choose a category first.');
      return;
    }
    this.pending.set(true);
    this.error.set('');
    this.fieldError.set('');
    request.subscribe({
      next: (created) => {
        this.pending.set(false);
        this.created.emit(created.id);
      },
      error: (e: { message?: string; fieldErrors?: { field: string; message: string }[] }) => {
        this.pending.set(false);
        const nameError = e.fieldErrors?.find((field) => field.field === 'name');
        if (nameError) this.fieldError.set(nameError.message);
        else this.error.set(apiErrorMessage(e, `Could not add the ${kind}.`));
      },
    });
  }
}
