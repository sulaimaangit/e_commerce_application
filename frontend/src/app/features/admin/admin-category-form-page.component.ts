import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AdminService } from './admin.service';
import {
  apiErrorMessage,
  applyApiFieldErrors,
  clearApiFieldErrors,
  serverFieldError,
} from '../../core/forms/api-field-errors';

@Component({
  selector: 'app-admin-category-form-page',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-category-form-page.component.html',
  styleUrl: './admin-category-form-page.component.scss',
})
export class AdminCategoryFormPageComponent {
  private readonly formBuilder = inject(FormBuilder);
  private readonly admin = inject(AdminService);
  readonly saving = signal(false);
  readonly error = signal('');
  readonly success = signal('');
  readonly form = this.formBuilder.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(100)]],
    description: ['', Validators.maxLength(500)],
  });

  showError(field: 'name' | 'description'): boolean {
    const control = this.form.controls[field];
    return control.invalid && (control.touched || control.dirty);
  }
  fieldError(field: 'name' | 'description', fallback: string): string {
    return serverFieldError(this.form.controls[field], fallback);
  }

  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.saving()) return;

    clearApiFieldErrors(this.form);
    this.saving.set(true);
    this.error.set('');
    this.success.set('');
    this.admin.createCategory(this.form.getRawValue()).subscribe({
      next: (category) => {
        this.form.reset();
        this.success.set(`Category “${category.name}” created.`);
        this.saving.set(false);
      },
      error: (error: { message?: string }) => {
        const mapped = applyApiFieldErrors(this.form, error);
        this.error.set(mapped ? '' : apiErrorMessage(error, 'Could not create the category.'));
        this.saving.set(false);
      },
    });
  }
}
