import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { AdminService } from './admin.service';
import { AddTaxonomyDialogComponent, TaxonomyKind } from './add-taxonomy-dialog.component';
import { Brand, Category } from '../../core/models/api.models';
import { TaxonomyService } from '../../core/services/taxonomy.service';
import { ProductService } from '../catalog/product.service';
import {
  apiErrorMessage,
  applyApiFieldErrors,
  clearApiFieldErrors,
  serverFieldError,
} from '../../core/forms/api-field-errors';

/** Value of the last "+ Add new …" option in each dropdown. */
export const ADD_NEW = -1;

@Component({
  selector: 'app-admin-product-form-page',
  imports: [ReactiveFormsModule, RouterLink, AddTaxonomyDialogComponent],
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
  private readonly taxonomy = inject(TaxonomyService);
  readonly addNew = ADD_NEW;
  /** Set when the route is /admin/products/:id/edit; null when creating a new product. */
  readonly productId = Number(this.route.snapshot.paramMap.get('id')) || null;
  readonly loading = signal(this.productId !== null);
  readonly confirmingDelete = signal(false);
  readonly deleting = signal(false);
  readonly pending = signal(false);
  readonly error = signal('');
  readonly dialog = signal<TaxonomyKind | null>(null);

  readonly brands = signal<Brand[]>([]);
  readonly categories = signal<Category[]>([]);
  private readonly brandId = signal<number | null>(null);
  readonly categoryId = signal<number | null>(null);
  private readonly subcategoryId = signal<number | null>(null);

  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    brandId: [null as number | null, Validators.required],
    categoryId: [null as number | null, Validators.required],
    subcategoryId: [null as number | null],
    description: ['', Validators.maxLength(1000)],
    price: [0.01, [Validators.required, Validators.min(0.01)]],
    stockQuantity: [0, [Validators.required, Validators.min(0), Validators.pattern(/^\d+$/)]],
    imageUrl: ['', [Validators.maxLength(1000), Validators.pattern(/^https?:\/\/\S+$/i)]],
    /** Extra gallery images, one address per line. */
    images: ['', galleryValidator],
    specs: this.fb.nonNullable.array<FormGroup<SpecControls>>([]),
  });

  /** Inactive entries are not offered for new choices, but stay visible if the product already uses them. */
  readonly brandOptions = computed(() =>
    this.brands().filter((brand) => brand.active || brand.id === this.brandId()),
  );
  readonly categoryOptions = computed(() =>
    this.categories().filter((category) => category.active || category.id === this.categoryId()),
  );
  readonly selectedCategory = computed(() =>
    this.categories().find((category) => category.id === this.categoryId()),
  );
  readonly subcategoryOptions = computed(() =>
    (this.selectedCategory()?.subcategories ?? []).filter(
      (sub) => sub.active || sub.id === this.subcategoryId(),
    ),
  );
  /** Shown disabled until a category is chosen, and hidden when the chosen category has none. */
  readonly showSubcategory = computed(
    () => this.categoryId() === null || this.subcategoryOptions().length > 0,
  );

  ngOnInit(): void {
    this.watchSelect('brandId', this.brandId, 'brand');
    this.watchSelect('categoryId', this.categoryId, 'category');
    this.watchSelect('subcategoryId', this.subcategoryId, 'subcategory');
    this.syncSubcategoryEnabled();
    this.form.controls.categoryId.valueChanges.subscribe(() => {
      this.syncSubcategoryEnabled();
      const sub = this.form.controls.subcategoryId.value;
      if (sub !== null && !this.selectedCategory()?.subcategories.some((s) => s.id === sub)) {
        this.form.controls.subcategoryId.setValue(null);
      }
    });

    forkJoin({
      brands: this.taxonomy.brands(true),
      categories: this.taxonomy.categories(true),
    }).subscribe({
      next: ({ brands, categories }) => {
        this.brands.set(brands);
        this.categories.set(categories);
      },
      error: (e) => this.error.set(apiErrorMessage(e, 'Could not load brands and categories.')),
    });

    if (this.productId === null) return;
    this.products.get(this.productId).subscribe({
      next: (product) => {
        this.form.patchValue({
          name: product.name,
          brandId: product.brandId,
          categoryId: product.categoryId,
          subcategoryId: product.subcategoryId,
          description: product.description ?? '',
          price: product.price,
          stockQuantity: product.stockQuantity,
          imageUrl: product.imageUrl ?? '',
          images: (product.images ?? []).join('\n'),
        });
        this.form.controls.specs.clear();
        (product.specs ?? []).forEach((spec) => this.addSpec(spec.label, spec.value));
        this.form.markAsPristine();
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(apiErrorMessage(e, 'Could not load the product.'));
        this.loading.set(false);
      },
    });
  }

  /** The subcategory can only be chosen once a category is. */
  private syncSubcategoryEnabled(): void {
    const control = this.form.controls.subcategoryId;
    if (this.form.controls.categoryId.value === null) control.disable({ emitEvent: false });
    else control.enable({ emitEvent: false });
  }

  showError(field: keyof typeof this.form.controls): boolean {
    const control = this.form.controls[field];
    return control.invalid && (control.touched || control.dirty);
  }
  fieldError(field: keyof typeof this.form.controls, fallback: string): string {
    return serverFieldError(this.form.controls[field], fallback);
  }

  /** The dialog created a record: refresh that list and select the new entry. */
  onCreated(id: number): void {
    const kind = this.dialog();
    this.dialog.set(null);
    if (kind === 'brand') {
      this.taxonomy.brands(true).subscribe((brands) => {
        this.brands.set(brands);
        this.form.controls.brandId.setValue(id);
      });
    } else {
      this.taxonomy.categories(true).subscribe((categories) => {
        this.categories.set(categories);
        if (kind === 'category') {
          this.form.controls.categoryId.setValue(id);
          this.form.controls.subcategoryId.setValue(null);
        } else {
          this.form.controls.subcategoryId.setValue(id);
        }
      });
    }
  }
  closeDialog(): void {
    this.dialog.set(null);
  }

  addSpec(label = '', value = ''): void {
    if (this.form.controls.specs.length >= MAX_SPECS) return;
    this.form.controls.specs.push(
      this.fb.nonNullable.group({
        label: [label, [Validators.required, Validators.maxLength(80)]],
        value: [value, [Validators.required, Validators.maxLength(300)]],
      }),
    );
  }
  removeSpec(index: number): void {
    this.form.controls.specs.removeAt(index);
    this.form.markAsDirty();
  }
  readonly maxSpecs = MAX_SPECS;

  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.pending()) return;
    clearApiFieldErrors(this.form);
    this.pending.set(true);
    const value = this.form.getRawValue();
    const request = {
      ...value,
      brandId: value.brandId as number,
      categoryId: value.categoryId as number,
      images: galleryLines(value.images),
      // rows left completely empty are ignored; half-filled rows are caught by the validators
      specs: value.specs
        .map((spec) => ({ label: spec.label.trim(), value: spec.value.trim() }))
        .filter((spec) => spec.label || spec.value),
    };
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
        this.error.set(
          mapped
            ? ''
            : apiErrorMessage(
                e,
                this.productId === null
                  ? 'Could not create the product.'
                  : 'Could not save the product.',
              ),
        );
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

  /**
   * Mirrors a dropdown into a signal. Choosing "+ Add new …" does not stick: the previous value is restored
   * and the dialog opens instead.
   */
  private watchSelect(
    field: 'brandId' | 'categoryId' | 'subcategoryId',
    mirror: { set(value: number | null): void },
    kind: TaxonomyKind,
  ): void {
    const control = this.form.controls[field];
    let previous: number | null = control.value;
    control.valueChanges.subscribe((value) => {
      if (value === ADD_NEW) {
        control.setValue(previous, { emitEvent: false });
        if (kind === 'subcategory' && this.categoryId() === null) return;
        this.dialog.set(kind);
        return;
      }
      previous = value;
      mirror.set(value);
    });
  }
}

const MAX_SPECS = 30;
const MAX_GALLERY = 8;
type SpecControls = { label: FormControl<string>; value: FormControl<string> };

export function galleryLines(text: string): string[] {
  return text.split(/\r?\n/).map((line) => line.trim()).filter(Boolean);
}

/** Up to eight http(s) addresses, one per line. */
function galleryValidator(control: AbstractControl<string>): ValidationErrors | null {
  const lines = galleryLines(control.value ?? '');
  if (lines.length > MAX_GALLERY) return { galleryCount: true };
  if (lines.some((line) => !/^https?:\/\/\S+$/i.test(line) || line.length > 1000)) return { galleryUrl: true };
  return null;
}
