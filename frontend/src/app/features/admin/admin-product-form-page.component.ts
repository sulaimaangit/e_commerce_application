import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AdminService } from './admin.service';
@Component({
  selector: 'app-admin-product-form-page',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page">
    <a routerLink="/admin/products">← Products</a><span class="eyebrow">Catalog</span>
    <h1>New product</h1>
    @if (error()) {
      <p class="error-text" role="alert">{{ error() }}</p>
    }
    <form class="surface form" [formGroup]="form" (ngSubmit)="submit()">
      <label>Name<input formControlName="name" maxlength="150" /></label
      ><label>Description<textarea formControlName="description" rows="3"></textarea></label>
      <div class="two">
        <label>Price<input formControlName="price" type="number" min="0.01" step="0.01" /></label
        ><label
          >Initial stock<input formControlName="stockQuantity" type="number" min="0" step="1"
        /></label>
      </div>
      <div class="two">
        <label>Brand<input formControlName="brand" /></label
        ><label>Category<input formControlName="category" /></label>
      </div>
      <label>Subcategory<input formControlName="subCategory" /></label
      ><label>Image URL<input formControlName="imageUrl" type="url" /></label
      ><button class="button" type="submit" [disabled]="form.invalid || pending()">
        {{ pending() ? 'Saving…' : 'Create product' }}
      </button>
    </form>
  </section>`,
  styles: [
    `
      .page {
        padding-block: 3rem;
        max-width: 48rem;
      }
      .page > a {
        display: block;
        color: var(--brand);
        font-weight: 700;
        text-decoration: none;
        margin-bottom: 1.5rem;
      }
      .page h1 {
        font-size: 2.7rem;
        letter-spacing: -0.06em;
      }
      .form {
        display: grid;
        gap: 1rem;
        padding: 1.2rem;
      }
      .form label {
        display: grid;
        gap: 0.4rem;
        font-size: 0.85rem;
        font-weight: 700;
      }
      .form input,
      .form textarea {
        min-height: 2.75rem;
        border: 1px solid var(--line);
        border-radius: 0.55rem;
        padding: 0.65rem;
        background: #fff;
      }
      .two {
        display: grid;
        grid-template-columns: 1fr 1fr;
        gap: 0.8rem;
      }
    `,
  ],
})
export class AdminProductFormPageComponent {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(AdminService);
  private readonly router = inject(Router);
  readonly pending = signal(false);
  readonly error = signal('');
  readonly form = this.fb.nonNullable.group({
    name: ['', Validators.required],
    description: [''],
    price: [0.01, [Validators.required, Validators.min(0.01)]],
    stockQuantity: [0, [Validators.required, Validators.min(0)]],
    brand: ['', Validators.required],
    category: ['', Validators.required],
    subCategory: [''],
    imageUrl: [''],
  });
  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.pending()) return;
    this.pending.set(true);
    this.service.createProduct(this.form.getRawValue()).subscribe({
      next: () => {
        this.pending.set(false);
        void this.router.navigateByUrl('/admin/products');
      },
      error: (e) => {
        this.error.set(e.message);
        this.pending.set(false);
      },
    });
  }
}
