import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { ProductService } from '../catalog/product.service';
import { AdminService } from './admin.service';
import {
  apiErrorMessage,
  applyApiFieldErrors,
  clearApiFieldErrors,
  serverFieldError,
} from '../../core/forms/api-field-errors';
@Component({
  selector: 'app-admin-product-form-page',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-product-form-page.component.html',
  styleUrl: './admin-product-form-page.component.scss',
})
export class AdminProductFormPageComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(AdminService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly products = inject(ProductService);
  /** Set when the route is /admin/products/:id/edit; null when creating a new product. */
  readonly productId = Number(this.route.snapshot.paramMap.get('id')) || null;
  readonly loading = signal(this.productId !== null);
  readonly confirmingDelete = signal(false);
  readonly deleting = signal(false);
  readonly pending = signal(false);
  readonly error = signal('');
  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    description: ['', Validators.maxLength(1000)],
    price: [0.01, [Validators.required, Validators.min(0.01)]],
    stockQuantity: [0, [Validators.required, Validators.min(0), Validators.pattern(/^\d+$/)]],
    brand: ['', [Validators.required, Validators.maxLength(100)]],
    category: ['', [Validators.required, Validators.maxLength(100)]],
    subCategory: ['', Validators.maxLength(100)],
    imageUrl: ['', [Validators.maxLength(1000), Validators.pattern(/^https?:\/\/\S+$/i)]],
  });

  ngOnInit(): void {
    if (this.productId === null) return;
    this.products.get(this.productId).subscribe({
      next: (product) => {
        this.form.patchValue({
          name: product.name,
          description: product.description ?? '',
          price: product.price,
          stockQuantity: product.stockQuantity,
          brand: product.brand,
          category: product.category,
          subCategory: product.subCategory ?? '',
          imageUrl: product.imageUrl ?? '',
        });
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(apiErrorMessage(e, 'Could not load the product.'));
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
  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.pending()) return;
    clearApiFieldErrors(this.form);
    this.pending.set(true);
    const request = this.form.getRawValue();
    const save =
      this.productId === null
        ? this.service.createProduct(request)
        : this.service.updateProduct(this.productId, request);
    save.subscribe({
      next: () => {
        this.pending.set(false);
        void this.router.navigateByUrl('/admin/products');
      },
      error: (e) => {
        const mapped = applyApiFieldErrors(this.form, e);
        this.error.set(mapped ? '' : apiErrorMessage(e, this.productId === null ? 'Could not create the product.' : 'Could not save the product.'));
        this.pending.set(false);
      },
    });
  }

  askDelete(): void {
    this.confirmingDelete.set(true);
  }
  cancelDelete(): void {
    this.confirmingDelete.set(false);
  }
  confirmDelete(): void {
    if (this.productId === null || this.deleting()) return;
    this.deleting.set(true);
    this.error.set('');
    this.service.deleteProduct(this.productId).subscribe({
      next: () => {
        this.deleting.set(false);
        void this.router.navigateByUrl('/admin/products');
      },
      error: (e) => {
        this.error.set(apiErrorMessage(e, 'Could not delete the product.'));
        this.deleting.set(false);
        this.confirmingDelete.set(false);
      },
    });
  }
}
