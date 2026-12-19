import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AdminService } from './admin.service';
@Component({
  selector: 'app-admin-product-form-page',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-product-form-page.component.html',
  styleUrl: './admin-product-form-page.component.scss',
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
